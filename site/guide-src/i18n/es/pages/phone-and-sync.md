# Sincronización entre ordenador y móvil

Escribe en tu escritorio con Mac, Windows o Linux, abre las mismas notas en tu teléfono Android o accede desde un navegador con **Noteelus Anywhere** (`/anywhere/`).

## 1. Instala Noteelus en Android mediante código QR

Si ya tienes Noteelus instalado en tu Mac, Windows o Linux, puedes enviar la app de Android directamente por tu red Wi-Fi doméstica:

1. Abre **Ajustes → Instalar en mi teléfono** en tu ordenador.
2. Escanea el código QR con la cámara de tu Android (ambos dispositivos deben estar en la misma red Wi-Fi).
3. Abre el enlace, permite la instalación cuando se solicite e inicia Noteelus.
4. Si tu ordenador está conectado a Google Drive, inicia sesión con la misma cuenta de Google en tu teléfono para descargar tus notas.

En móvil y web, abre **Ajustes → Notas y datos → Instalar en mi ordenador** para compartir, copiar o abrir enlaces directos de descarga para macOS, Windows y Linux.

::media{light="/assets/guide/guide-phone-install.jpg?v=3" dark="/assets/guide/guide-phone-install-dark.jpg?v=3" alt="Ventana Instalar en mi teléfono de Noteelus mostrando un código QR e instrucciones paso a paso para Android." caption="Envía el instalador de Android directamente desde tu ordenador por Wi-Fi local con un código QR."}

## 2. Noteelus Anywhere (aplicación web)

Abre [Noteelus Anywhere](/anywhere/) en cualquier navegador moderno para leer y editar tus notas y bóvedas cifradas sincronizadas con Google Drive sin instalar una aplicación:

- **Sesión limitada a la pestaña**: Al recargar mantienes la sesión abierta en la misma pestaña, con la opción **Recordar este dispositivo** (desactivada por defecto) para volver a conectarte en un clic.
- **Reproducción cifrada en memoria**: Las fotos, audios y vídeos cifrados se descifran directamente en la RAM sin caché sin cifrar en disco.

## 3. Sincroniza entre dispositivos con Google Drive y Agenda

La sincronización con Google Drive y Google Calendar es opcional. Cuando la activas en **Ajustes → Google Drive y Agenda**:

- **Privado en tu propio Drive**: Noteelus crea una única carpeta `Noteelus` en tu Google Drive y solo puede acceder a los archivos que crea dentro de ella. No puede ver tus demás archivos ni fotos de Drive.
- **Sincronización directa**: Los datos viajan directamente entre tus dispositivos y Google Drive, sin ningún servidor intermedio de Noteelus.
- **Una cuenta de Google por Espacio**: Sincroniza **Personal** con tu Gmail personal, **Trabajo** con tu cuenta profesional y mantén un Espacio privado como **Solo local**.
- **Un único inicio de sesión para Agenda y Drive**: Iniciar sesión una vez conecta Drive y Google Calendar a la vez (o puedes añadir cuentas solo para el calendario). Tus imanes, tareas, metas y notas fijadas se sincronizan en privado dentro de la carpeta `Noteelus` en Drive.
- **Protección ante conflictos**: Si editas la misma nota sin conexión en dos dispositivos, Noteelus conserva ambas versiones en lugar de sobrescribir cambios en silencio.

> [!tip] Cierre de sesión local
> Desconectar Google Drive en Ajustes solo cierra la sesión en ese dispositivo. Una casilla opcional te permite conservar tus notas locales en ese equipo o eliminarlas limpiamente.

## 4. Ahorra espacio en el móvil con almacenamiento multimedia inteligente

En **Ajustes → Google Drive → Almacenamiento multimedia predeterminado**, decide cómo se guardan los archivos adjuntos en cada dispositivo:

- **Local**: Mantiene cada foto, vídeo y PDF descargado sin conexión en ese dispositivo.
- **Archivos grandes en Drive** (vídeos y archivos ≥ 3 MB en Drive): Guarda las fotos pequeñas en local mientras deja vídeos y archivos más pesados en Drive, reproduciendo los vídeos bajo demanda cuando pulsas Reproducir.
- **Todo en línea**: Reduce al mínimo el uso de almacenamiento local descargando los adjuntos solo cuando los abres.

::media{light="/assets/comp-mobile.jpg?v=7" dark="/assets/comp-mobile-dark.jpg?v=7" alt="Noteelus en Android mostrando una nota de viaje sincronizada." caption="Consulta y edita tus notas sincronizadas en teléfonos y tabletas Android, con soporte para iPhone e iPad en desarrollo."}

## 5. Actualizaciones delta rápidas y copias de seguridad locales en ZIP

En macOS, Windows, Linux y Android, Noteelus descarga automáticamente **actualizaciones delta** compactas al pasar entre versiones recientes y recurre al instalador completo cuando hace falta.

Incluso sin Google Drive, puedes hacer copias de seguridad o exportar todo cuando quieras:

- **Copia de seguridad automática en ZIP**: Elige cualquier carpeta de tu ordenador o disco externo en **Ajustes → Copia de seguridad automática** para guardar archivos `.zip` periódicos de forma automática.
- **Exportar como PDF o imagen**: Guarda cualquier nota como PDF imprimible (conservando tablas, gráficos y mapas encuadrados) o como imagen de alta resolución.
- **Descargar como Markdown + `media/`**: Exporta una nota, carpeta, contenedor o todo un Espacio. Todas las fotos, vídeos o PDF referenciados se incluyen automáticamente en una carpeta `media/` dentro de un archivo `.zip` para que sigan siendo legibles en cualquier programa.
