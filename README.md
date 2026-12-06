# Readwood

App móvil para Android hecha en Kotlin y Jetpack Compose para escribir, publicar y leer novelas por capítulos.

## Qué es

Readwood es una aplicación de lectura y escritura de historias. Permite a los autores redactar capítulos con formato desde su teléfono, programar cuándo se publican y organizar sus novelas, mientras que los lectores pueden explorar obras por género, seguir a sus autores favoritos y descargar capítulos para leer sin internet.

## Por qué

La mayoría de las apps de lectura en móvil solo tienen un cuadro de texto plano para escribir y obligan a usar una computadora si quieres dar formato o programar entregas. Hice Readwood para que cualquier autor pueda maquetar sus capítulos (negritas, cursivas, alineación, tamaños de texto e imágenes) y controlar sus fechas de salida directamente desde Android.

## Prerrequisitos

- Android Studio (Ladybug o superior)
- JDK 17
- SDK de Android (mínimo API 24 / Android 7.0, target API 34+)
- Un proyecto en Firebase con **Authentication** y **Cloud Firestore** activos (necesitas tu archivo `google-services.json`)
- Git

## Cómo funciona

1. **Cuentas y perfiles:** Los usuarios se registran e inician sesión con Firebase Auth para publicar obras o guardar su lista de lectura.
2. **Editor de capítulos:** El texto se guarda mediante un sistema propio de etiquetas (`[FMT]`, `[P]`, `[IMG]`) que conserva negritas, cursivas, colores, alineación por párrafo e ilustraciones incrustadas sin mostrar código crudo al lector.
3. **Publicación y programación:** Un capítulo puede guardarse como borrador, publicarse al momento o programarse con fecha y hora. Para mantener el orden de la historia, la app bloquea la creación de un nuevo capítulo si todavía hay uno pendiente por salir en esa novela.
4. **Lector y modo offline:** Los lectores ajustan el tamaño de letra, reaccionan, comentan y guardan capítulos en el almacenamiento local de la app para leer sin conexión.

## Stack tecnológico

- **Lenguaje:** Kotlin
- **UI:** Jetpack Compose + Material 3
- **Backend y BD:** Firebase Authentication y Cloud Firestore
- **Modo sin conexión:** Almacenamiento local en dispositivo (`OfflineStorage`)
- **Imágenes:** Compresión y conversión a Base64 con `Bitmap` / `ImageBitmap`
- **CI/CD:** GitHub Actions (compilación y releases automáticos)

## Cómo desarrollar

1. Clona el repositorio:
   ```bash
   git clone [https://github.com/TU_USUARIO/readwood.git](https://github.com/TU_USUARIO/readwood.git)
   cd readwood
