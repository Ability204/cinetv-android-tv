# CineTV — Aplicación para Android TV (Unidad III)

Aplicación de televisión inteligente desarrollada con **Jetpack Compose for TV**.
Simula una plataforma de streaming navegable por completo con el **control remoto (D-pad)**.

**Alumno:** Luis Joel Gómez Herrera — 9°A
**Materia:** Desarrollo para Dispositivos Inteligentes
**Docente:** Mtra. Xóchitl Mendoza Piscil
**Universidad Tecnológica de Puebla**

---

## Requisitos de la Unidad III y cómo se cumplen

| Requisito | Implementación |
|---|---|
| Diseño de la aplicación | Catálogo estilo streaming: barra superior, banner principal y filas de tarjetas con foco animado |
| Navegación | Control remoto: flechas para moverse, OK para entrar, ATRÁS para regresar al catálogo |
| Protector de pantalla | Se activa solo tras unos segundos sin actividad y se quita con cualquier tecla |
| Derechos de autor | Aviso de copyright fijo en la parte inferior de la pantalla |
| Fecha | Fecha completa en español en la barra superior |
| Hora | Reloj digital con segundos, actualizado en tiempo real |
| Reproductor de música | 3 pistas propias con carátula, visualizador, barra de avance y play/pausa |
| Videojuego | **Cinetris**, juego original de piezas tipo Tetris hecho desde cero |
| Reproductor de video | 2 películas en video reales incluidas en la app |
| Extra: clima | Temperatura y condición actual de **Puebla** consultadas en línea (API Open-Meteo) |

## Tecnologías

- Kotlin
- Jetpack Compose for TV (manejo de foco: `FocusRequester`, `focusable`, `onPreviewKeyEvent`)
- `AudioTrack` para el audio y `VideoView` para el video
- Interfaz Leanback de Android TV (`LEANBACK_LAUNCHER`)
- Gradle Kotlin DSL

## Controles

| Tecla | Acción |
|---|---|
| Flechas | Mover el foco entre tarjetas y secciones |
| OK / Centro | Abrir la opción seleccionada |
| ATRÁS | Volver al catálogo |
| 1 · 2 · 3 · 4 | Ir directo a Inicio · Películas · Música · Cinetris |

Dentro de **Cinetris**: flechas para mover y girar la pieza, abajo para bajar rápido.
Dentro de **Música** y **Películas**: flechas para cambiar de pista o de película, OK para play/pausa.

## Cómo ejecutar

1. Abrir el proyecto en Android Studio.
2. Crear un emulador de **Android TV (1080p)**, API 34 o superior.
3. Presionar **Run ▶**.
