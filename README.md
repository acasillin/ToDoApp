ToDoApp — Gestor de Tareas Inteligente para Android

Aplicación móvil nativa desarrollada en **Kotlin** para Android bajo el patrón de arquitectura **MVVM**, diseñada para la gestión multiusuario de tareas con persistencia híbrida local e interacción mediante sensores de hardware.

Características Principales
Autenticación Multiusuario: Registro e inicio de sesión local con validación de credenciales y aislamiento de tareas por cuenta 
Gestión de Tareas : Creación, actualización cíclica de estados, eliminación e historial de tareas finalizadas con opción de restauración.
Búsqueda y Filtrado: Filtrado instantáneo por texto  y por categorías mediante chips dinámicos.
Integración de Sensores de Hardware:
Acelerómetro Detecta sacudidas del teléfono para completar la primera tarea pendiente previa confirmación del usuario.
Sensor de Luz Ambiental:  Cambia automáticamente entre Modo Claro y Modo Oscuro según la iluminación del entorno (*lux*) con control anti-parpadeo.
Preferencias Personalizadas por Usuario:** Persistencia reactiva de sesión, tema visual, idioma y notificaciones de forma independiente para cada cuenta registrada.
