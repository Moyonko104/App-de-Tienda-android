# Mi Tienda (Android)

Port a Android de "Administrador de Tienda". App nativa (Kotlin + Jetpack Compose),
misma base de datos SQLite que la versión de escritorio.

## Compilar el APK en GitHub
1. Crear un repositorio nuevo y subir **el contenido de esta carpeta** (tiene que quedar
   `.github/workflows/build.yml`, `app/`, `build.gradle.kts`, etc. en la raíz del repo).
2. Ir a la pestaña **Actions** → "Compilar APK" → se ejecuta solo al subir (o "Run workflow").
3. Cuando termina (3-6 min), entrar a la ejecución y bajar el artefacto **MiTienda-apk**.
   Adentro está `app-debug.apk`.
4. Pasarlo al celular e instalarlo (hay que permitir "instalar apps de orígenes desconocidos").

## Datos
- La primera vez que se abre carga el catálogo de `tienda.db` (75 productos, incluido en `assets/`).
- **Más → Guardar copia de seguridad** exporta todo a un archivo `.db`.
- **Más → Restaurar copia** carga un `.db` (sirve también para traer el `tienda.db` de la PC).
- Cada mes se hace una copia automática dentro de la app.

## Logo / ícono
Está en `app/src/main/res/drawable/ic_launcher.xml` (vector). Se puede reemplazar por un PNG
llamado `ic_launcher.png` en `res/drawable` (borrando el .xml).

## Firma y actualizaciones
El APK se firma siempre con `app/mitienda.keystore`, así que cada versión nueva se instala
ENCIMA de la anterior sin borrar datos. Conviene dejar el repositorio en **privado**.

## Privacidad
La app no tiene permiso de internet y no usa servicios en segundo plano. Al terminar cada
compilación, GitHub Actions imprime la lista de permisos del APK ("Mostrar permisos del APK").
