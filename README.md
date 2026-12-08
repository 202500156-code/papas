# Readwood

Aplicación móvil nativa para Android enfocada en la lectura, organización y seguimiento de libros y documentos personales.

## Qué es

Readwood es una aplicación nativa de Android diseñada para gestionar una biblioteca personal de lectura, registrar el avance de cada libro o documento y mantener la información sincronizada en la nube con acceso sin conexión.

## Por qué se hizo esta idea y no otra

Se eligió desarrollar esta aplicación móvil nativa frente a otras alternativas (como aplicaciones web o gestores genéricos de notas) por tres razones:

1. **Experiencia móvil nativa:** La lectura prolongada exige fluidez visual, tiempos de respuesta inmediatos y controles táctiles directos que Jetpack Compose ofrece de forma nativa en Android.
2. **Disponibilidad sin conexión:** Al combinar almacenamiento local con sincronización en la nube, el usuario puede continuar leyendo sin depender de una conexión constante a internet.
3. **Enfoque específico:** Centraliza el seguimiento de lecturas y documentos en una interfaz dedicada y libre de distracciones.

## Prerrequisitos

* **Para instalar y ejecutar la aplicación (Android):**
  * Dispositivo físico o emulador con Android 8.0 (API 26) o superior.
  * Permiso habilitado en el sistema para instalar aplicaciones desde orígenes desconocidos.
* **Para desarrollar y compilar el proyecto:**
  * Android Studio (Ladybug o superior).
  * Java Development Kit (JDK) 17.
  * Archivo `google-services.json` vinculado a un proyecto de Firebase (incluido en la carpeta `app/`).

## Cómo instalarla

Esta aplicación es nativa únicamente para **Android** (no aplica para iOS ni plataformas de escritorio).

1. Descarga el archivo instalador desde el último Release del repositorio:  
   [https://github.com/202500156-code/papas/releases/latest/download/Readwood.apk](https://github.com/202500156-code/papas/releases/latest/download/Readwood.apk)
2. Abre el archivo `Readwood.apk` descargado en tu dispositivo Android.
3. Si el sistema lo solicita, autoriza la instalación desde el navegador o gestor de archivos y presiona **Instalar**.

## Cómo funciona

1. **Inicio de sesión:** El usuario crea una cuenta o inicia sesión mediante Firebase Authentication para vincular su biblioteca personal.
2. **Gestión de lecturas:** Desde la pantalla principal puede agregar títulos, consultar su lista de libros y actualizar su progreso de lectura.
3. **Sincronización:** Los registros y avances se almacenan en Cloud Firestore para respaldar la información entre sesiones.

## Imagenes de como funciona
<img width="250" height="600" alt="image" src="https://github.com/user-attachments/assets/9e4d1644-7f17-4e56-9852-0fa9738faaac" />
<img width="250" height="600" alt="image" src="https://github.com/user-attachments/assets/1070befd-11d4-435e-a29e-56c70f97fd5d" />
<img width="250" height="600" alt="image" src="https://github.com/user-attachments/assets/f6e01bcd-0706-4603-8d76-c043f5b1c026" />
<img width="250" height="600" alt="image" src="https://github.com/user-attachments/assets/802d0bca-578d-4895-a776-061839de9f7e" />
<img width="250" height="600" alt="image" src="https://github.com/user-attachments/assets/2aa60221-55b3-43a5-bdb2-a85c08234591" />
<img width="250" height="600" alt="image" src="https://github.com/user-attachments/assets/a90dbf45-7f0a-4e94-b2bf-5d64bea33c50" />
<img width="250" height="600" alt="image" src="https://github.com/user-attachments/assets/442ca44b-b724-4b71-95a1-84a40ad8ee12" />




## Stack tecnológico

* **Lenguaje:** Kotlin
* **Interfaz de usuario:** Jetpack Compose (Material Design 3)
* **Autenticación y base de datos:** Firebase Authentication y Cloud Firestore
* **Construcción y dependencias:** Gradle (Kotlin DSL)
* **Integración y entrega continua (CI/CD):** GitHub Actions

## Cómo desarrollar la app

1. Clona este repositorio en tu equipo:

       git clone [https://github.com/202500156-code/papas.git](https://github.com/202500156-code/papas.git)

2. Abre Android Studio, selecciona **File > Open** y elige la carpeta raíz del proyecto.
3. Espera a que finalice **Gradle Sync** para descargar todas las dependencias.
4. Ejecuta la aplicación en un emulador o dispositivo Android conectado por depuración USB con el botón **Run**.

## Cómo compilarla

* **Compilación local (desde la terminal en la raíz del proyecto):**

      ./gradlew assembleDebug

  El archivo resultante se genera en `app/build/outputs/apk/debug/ReadWood.apk`.

* **Compilación automática (CI/CD):**
  Cada `push` realizado a la rama `main` ejecuta el flujo de GitHub Actions (`.github/workflows/release.yml`), el cual compila el proyecto, renombra el binario a `Readwood.apk` y publica un nuevo Release en GitHub.
