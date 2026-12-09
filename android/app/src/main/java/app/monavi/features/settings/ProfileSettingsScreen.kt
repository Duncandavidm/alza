package app.monavi.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.monavi.data.Backend
import app.monavi.data.model.MaritalStatus
import app.monavi.data.model.ProfileGender
import app.monavi.data.model.ProfileSettingsRow
import app.monavi.data.repo.AuthRepository
import app.monavi.data.repo.EmailVerificationRepository
import app.monavi.data.repo.ProfileRepository
import app.monavi.ui.components.IosTextField
import app.monavi.ui.components.ListRow
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviTheme
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import app.monavi.core.i18n.tr

// Port de MonAvi/Features/Settings/ProfileSettingsView.swift ("Mi perfil").

/** Reglas puras de ProfileSettingsViewModel (las mismas que el check de `profiles.phone`). */
internal object ProfileSettingsLogic {
    private val phonePattern = Regex("^\\+?[0-9 ()-]{7,20}$")

    /** Edades del selector. */
    val ageRange = 18..99
    /** Rango del Stepper de dependientes. */
    val dependentsRange = 0..10

    val PHONE_ERROR: String get() = tr("Escribe un teléfono válido: de 7 a 20 dígitos; puede llevar +, espacios, guiones o paréntesis.")
    val PHONE_SAVE_ERROR: String get() = tr("Revisa tu teléfono: de 7 a 20 dígitos; puede llevar +, espacios, guiones o paréntesis.")

    /** Edad válida (1 a 120), null si está vacío; `Result.failure` si no es una edad razonable. */
    fun parseAge(text: String): Result<Int?> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return Result.success(null)
        val age = trimmed.toIntOrNull()
        return if (age != null && age in 1..120) Result.success(age) else Result.failure(IllegalArgumentException("invalid"))
    }

    /** Teléfono sin espacios a los lados o null si quedó vacío; falla si no cumple el formato. */
    fun parsePhone(text: String): Result<String?> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return Result.success(null)
        return if (phonePattern.matches(trimmed)) Result.success(trimmed) else Result.failure(IllegalArgumentException("invalid"))
    }

    /** Texto vacío -> null (para mandar `null` y no ""). */
    fun cleanedText(text: String): String? = text.trim().ifEmpty { null }

    fun phoneError(phone: String): String? = if (parsePhone(phone).isFailure) PHONE_ERROR else null

    /** 18 a 99 y, si el perfil traía una edad fuera de ese rango, también esa (para no perderla). */
    fun ageOptions(age: Int?): List<Int> {
        val options = ageRange.toMutableList()
        if (age != null && age !in ageRange) {
            options.add(age)
            options.sort()
        }
        return options
    }

    /** "Apple", "Correo y contraseña" o "Google", según `app_metadata.provider`. */
    fun signInMethod(provider: String?): String? = when (provider?.lowercase()) {
        "apple" -> "Apple"
        "email" -> tr("Correo y contraseña")
        "google" -> "Google"
        else -> null
    }
}

data class ProfileUiState(
    val email: String? = null,
    val signInMethod: String? = null,
    val isEmailVerified: Boolean? = null,
    val fullName: String = "",
    val phone: String = "",
    val age: Int? = null,
    val gender: ProfileGender? = null,
    val maritalStatus: MaritalStatus? = null,
    val dependentsCount: Int? = null,
    val occupation: String = "",
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val didSave: Boolean = false,
    val isSigningOut: Boolean = false,
    val errorMessage: String? = null,
)

class ProfileActions(
    val onChange: (ProfileUiState) -> Unit = {},
    val verifyEmail: () -> Unit = {},
    val openReferral: () -> Unit = {},
    val save: () -> Unit = {},
    val signOut: () -> Unit = {},
    val openDeleteAccount: () -> Unit = {},
    val dismissError: () -> Unit = {},
)

@Composable
internal fun ProfileSettingsScreen(
    onBack: () -> Unit,
    onNavigate: (SettingsRoute) -> Unit,
    destinations: SettingsDestinations,
) {
    val scope = rememberCoroutineScope()
    val user = remember { Backend.client.auth.currentUserOrNull() }
    var state by remember {
        mutableStateOf(
            ProfileUiState(
                email = user?.email?.trim()?.ifEmpty { null },
                signInMethod = ProfileSettingsLogic.signInMethod((user?.appMetadata?.get("provider") as? JsonPrimitive)?.contentOrNull),
            ),
        )
    }
    var showEmailVerification by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val userId = Backend.userId ?: return@LaunchedEffect
        state = state.copy(isLoading = true)
        state = runCatching { ProfileRepository.fetchSettings(userId) }.fold(
            onSuccess = { row ->
                state.copy(
                    fullName = row.fullName ?: "",
                    phone = row.phone ?: "",
                    age = row.age,
                    gender = ProfileGender.fromRaw(row.gender),
                    maritalStatus = MaritalStatus.fromRaw(row.maritalStatus),
                    dependentsCount = row.dependentsCount,
                    occupation = row.occupation ?: "",
                    didSave = false,
                    isLoading = false,
                )
            },
            onFailure = { state.copy(isLoading = false, errorMessage = tr("No se pudo cargar tu perfil: %@", it.localizedMessage ?: it)) },
        )
        // Si falla la consulta, no se muestra nada (nil).
        state = state.copy(isEmailVerified = runCatching { EmailVerificationRepository.isVerified(userId) }.getOrNull())
    }

    fun save() {
        val userId = Backend.userId ?: return
        val phone = ProfileSettingsLogic.parsePhone(state.phone).getOrElse {
            state = state.copy(errorMessage = ProfileSettingsLogic.PHONE_SAVE_ERROR)
            return
        }
        scope.launch {
            state = state.copy(isSaving = true)
            val row = ProfileSettingsRow(
                fullName = ProfileSettingsLogic.cleanedText(state.fullName),
                phone = phone,
                age = state.age,
                gender = state.gender?.raw,
                maritalStatus = state.maritalStatus?.raw,
                dependentsCount = state.dependentsCount,
                occupation = ProfileSettingsLogic.cleanedText(state.occupation),
            )
            state = runCatching { ProfileRepository.saveSettings(userId, row) }.fold(
                onSuccess = { state.copy(isSaving = false, didSave = true) },
                onFailure = { state.copy(isSaving = false, errorMessage = tr("No se pudo guardar tu perfil: %@", it.localizedMessage ?: it)) },
            )
        }
    }

    ProfileSettingsContent(
        state = state,
        onBack = onBack,
        actions = ProfileActions(
            // Cualquier cambio en los datos apaga el "Guardado".
            onChange = { state = it.copy(didSave = false) },
            verifyEmail = { showEmailVerification = true },
            openReferral = { onNavigate(SettingsRoute.Referral) },
            save = ::save,
            signOut = {
                scope.launch {
                    state = state.copy(isSigningOut = true)
                    AuthRepository.signOut()
                    state = state.copy(isSigningOut = false)
                }
            },
            openDeleteAccount = { onNavigate(SettingsRoute.DeleteAccount) },
            dismissError = { state = state.copy(errorMessage = null) },
        ),
    )

    if (showEmailVerification) {
        destinations.emailVerification(
            { state = state.copy(isEmailVerified = true) },
            { showEmailVerification = false },
        )
    }
}

@Composable
fun ProfileSettingsContent(state: ProfileUiState, onBack: (() -> Unit)?, actions: ProfileActions) {
    val colors = MonAviTheme.colors
    SettingsPage(title = tr("Mi perfil"), onBack = onBack) {
        SettingsSection(header = tr("Cuenta")) {
            ListRow(
                tr("Correo"),
                trailing = {
                    Text(
                        state.email ?: tr("Sin correo"),
                        style = MonAviTheme.type.body,
                        color = colors.secondaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 24.dp),
                    )
                },
            )
            state.signInMethod?.let {
                Sep(icon = false)
                LabeledRow(tr("Inicio de sesión"), it)
            }
            if (state.email != null) {
                when (state.isEmailVerified) {
                    true -> {
                        Sep(icon = false)
                        TextRow(tr("Correo verificado ✓"), color = MonAviBrand.primaryDark)
                    }
                    false -> {
                        Sep(icon = false)
                        ButtonRow(tr("Verificar correo"), actions.verifyEmail, icon = Icons.Outlined.MarkEmailUnread)
                    }
                    null -> Unit
                }
            }
        }

        SettingsSection(footer = tr("Comparte tu código y gana cashback por cada amigo que se una.")) {
            ListRow(tr("Invita amigos"), icon = Icons.Filled.CardGiftcard, showsChevron = true, onClick = actions.openReferral)
        }

        SettingsSection(
            header = tr("Datos personales"),
            footer = tr("Opcional. Nos ayuda a darte consejos acordes a tu etapa de vida y a entender, de forma anónima y agregada, qué compran las personas como tú."),
        ) {
            FieldRow { IosTextField(state.fullName, { actions.onChange(state.copy(fullName = it)) }, tr("Nombre")) }
            Sep(icon = false)
            FieldRow {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    IosTextField(state.phone, { actions.onChange(state.copy(phone = it)) }, tr("Teléfono"), keyboardType = KeyboardType.Phone)
                    ProfileSettingsLogic.phoneError(state.phone)?.let {
                        Text(it, style = MonAviTheme.type.caption, color = MonAviBrand.alert)
                    }
                }
            }
            Sep(icon = false)
            MenuPickerRow(
                tr("Edad"),
                selected = state.age,
                options = listOf<Int?>(null) + ProfileSettingsLogic.ageOptions(state.age),
                label = { it?.let { age -> tr("%lld años", age) } ?: tr("Sin especificar") },
                onSelect = { actions.onChange(state.copy(age = it)) },
            )
            Sep(icon = false)
            MenuPickerRow(
                tr("Género"),
                selected = state.gender,
                options = listOf<ProfileGender?>(null) + ProfileGender.entries,
                label = { it?.displayName ?: tr("Sin especificar") },
                onSelect = { actions.onChange(state.copy(gender = it)) },
            )
            Sep(icon = false)
            MenuPickerRow(
                tr("Estado civil"),
                selected = state.maritalStatus,
                options = listOf<MaritalStatus?>(null) + MaritalStatus.entries,
                label = { it?.displayName ?: tr("Sin especificar") },
                onSelect = { actions.onChange(state.copy(maritalStatus = it)) },
            )
            Sep(icon = false)
            // nil se muestra como "Sin especificar" y arranca en 0 al tocar el Stepper.
            StepperRow(
                tr("Dependientes"),
                value = state.dependentsCount ?: 0,
                range = ProfileSettingsLogic.dependentsRange,
                onValueChange = { actions.onChange(state.copy(dependentsCount = it)) },
                valueText = state.dependentsCount?.toString() ?: tr("Sin especificar"),
            )
            Sep(icon = false)
            FieldRow {
                IosTextField(
                    state.occupation,
                    { actions.onChange(state.copy(occupation = it)) },
                    tr("Ocupación (ej. empleado, dueño de un negocio...)"),
                    singleLine = false,
                )
            }
        }

        SettingsSection(
            footer = if (state.didSave) tr("Tus datos se guardaron.") else null,
            footerColor = MonAviBrand.primaryDark,
        ) {
            val enabled = !state.isSaving && !state.isLoading && ProfileSettingsLogic.phoneError(state.phone) == null
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = MonAviDimens.listRowMinHeight)
                    .iosClickable(enabled = enabled, pressedAlpha = 0.5f, onClick = actions.save)
                    .padding(vertical = 11.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tint = if (enabled || state.isSaving) MonAviBrand.primary else colors.tertiaryLabel
                when {
                    state.isSaving -> app.monavi.ui.components.IosActivityIndicator()
                    state.didSave -> {
                        Icon(Icons.Filled.CheckCircle, null, tint = tint, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Guardado"), style = MonAviTheme.type.body, color = tint)
                    }
                    else -> Text(tr("Guardar"), style = MonAviTheme.type.body, color = tint)
                }
            }
        }

        SettingsSection(header = tr("Sesión")) {
            ButtonRow(
                tr("Cerrar sesión"),
                actions.signOut,
                icon = Icons.AutoMirrored.Filled.Logout,
                destructive = true,
                loading = state.isSigningOut,
                enabled = !state.isSigningOut,
            )
            Sep()
            ListRow(
                tr("Eliminar cuenta"),
                icon = Icons.Filled.Delete,
                iconTint = colors.systemRed,
                titleColor = colors.systemRed,
                showsChevron = true,
                onClick = actions.openDeleteAccount,
            )
        }
    }
    ErrorAlert(state.errorMessage, actions.dismissError)
}

/** Fila con un campo de texto (`TextField` dentro de un `Form`). */
@Composable
internal fun FieldRow(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MonAviDimens.listRowMinHeight)
            .padding(horizontal = MonAviDimens.listRowHorizontalPadding, vertical = 11.dp),
        verticalArrangement = Arrangement.Center,
    ) { content() }
}
