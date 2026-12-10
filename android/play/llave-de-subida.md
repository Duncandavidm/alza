# Llave de subida (para firmar el .aab)

Google Play guarda la llave final de la app (Play App Signing). Tú solo creas
una **llave de subida**; si algún día se pierde, Google deja cambiarla.

La llave y sus contraseñas **nunca** van en el chat ni en el repositorio.

## 1. Crear la llave (una vez, en tu Mac)

En Terminal:

```bash
keytool -genkeypair -v -keystore ~/monavi-upload.jks -alias monavi-upload -keyalg RSA -keysize 4096 -validity 10000
```

Te pide una contraseña (inventa una larga y guárdala en tu gestor de
contraseñas) y unos datos (nombre, país); puedes dejar los datos simples.
Cuando pregunte la contraseña de la llave, usa la misma.

Guarda una copia de `~/monavi-upload.jks` en un lugar seguro (no en el repo).

## 2. Pasarla a GitHub como secretos

```bash
base64 -i ~/monavi-upload.jks | pbcopy
```

Eso copia la llave en texto. En GitHub: repositorio **alza** → Settings →
Secrets and variables → Actions → **New repository secret**, y crea estos 4:

| Nombre | Valor |
|---|---|
| `MONAVI_UPLOAD_KEYSTORE_BASE64` | lo que copiaste (pegar) |
| `MONAVI_UPLOAD_STORE_PASSWORD` | la contraseña |
| `MONAVI_UPLOAD_KEY_ALIAS` | `monavi-upload` |
| `MONAVI_UPLOAD_KEY_PASSWORD` | la contraseña |

## 3. Listo

Desde ahí, cada vez que cambie Android, GitHub (Actions → **Android**) deja el
archivo **monavi-play-aab** en la sección *Artifacts* del run. Ese `.aab` es el
que se sube a Play Console (Prueba interna → Crear versión).

Cada versión nueva que subas a Play necesita un `versionCode` más alto
(`android/app/build.gradle.kts`); eso lo subo yo cuando preparemos cada versión.
