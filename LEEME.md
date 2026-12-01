# Gymapp

App Android para seguir el entrenamiento de fuerza en el gimnasio. Interfaz en **catalán** (se puede cambiar a **castellano** en Ajustes), funciona sin conexión e importa directamente el Excel de la entrenadora con todo el historial.

---

## 1. Instalar la app en el móvil (sin instalar nada en el ordenador)

Cada vez que se sube un cambio a la rama `main`, GitHub compila la app automáticamente y publica el archivo `Gymapp.apk`.

1. En el móvil Android, abre el navegador e inicia sesión en GitHub (si el repositorio es privado, tienes que estar conectado).
2. Ve a la página del repositorio → **Releases** (columna derecha) → **latest** → toca **Gymapp.apk**.
   - Enlace directo: `https://github.com/Esnaipah/Gymapp/releases/latest/download/Gymapp.apk`
3. Cuando termine la descarga, toca el archivo. Android te pedirá permiso para **«Instalar apps desconocidas»** desde el navegador: actívalo solo para esa app y vuelve atrás.
4. Toca **Instalar**. Si Play Protect avisa de que la app es desconocida, toca **Instalar de todas formas** (es normal en apps que no están en Google Play).
5. Abre **Gymapp**.

**Actualizar:** repite los pasos 2 a 4. La app se instala encima de la anterior **sin perder los datos**, porque siempre se firma con la misma clave (`app/debug.keystore`).

> Si GitHub no muestra ninguna Release: ve a la pestaña **Actions** del repositorio, abre la última ejecución de «Android APK» y descarga el artefacto **Gymapp-apk** (es un .zip que contiene el APK).

## 2. Primeros pasos en la app

1. **Importar la rutina de la entrenadora:** desde WhatsApp, Drive o el correo, abre el Excel con **«Abrir con» → Gymapp**, o desde la app ve a **Avui → Importa una rutina → Tria un fitxer**.
   - Verás un resumen (días, ejercicios, cuántos entrenos del historial se importan). Toca **Importa**.
   - La rutina queda activa, los días por semana se adaptan (p. ej. a 4) y las gráficas ya muestran todo el historial.
2. **Entrenar:** **Avui → Comença l'entrenament d'avui**. Cada serie ya trae el peso y las repeticiones de la última vez: si haces lo mismo, solo toca **Fet**. El descanso arranca solo y el móvil vibra al acabar, aunque tengas la pantalla apagada.
3. **Terminar:** botón **Acaba** arriba a la derecha → resumen con duración, volumen y récords.

Si no tienes un Excel, puedes **crear una rutina** (por defecto, 3 días: pierna, tren superior y cuerpo completo) o **generarla con IA**: rellenas tus preferencias, copias el prompt, lo pegas en Claude o ChatGPT y luego pegas la respuesta en la app.

## 3. Formatos que se pueden importar

| Formato | Ejemplo | Qué crea |
|---|---|---|
| Excel de la entrenadora (`.xlsx`) | Hojas `SEMANA 1…N`, bloques `DÍA 1…`, columnas `REPS/KGs/RIR` ×4 series | Rutina (de la última semana) **e historial** de todas las semanas con datos |
| Celdas copiadas de ese Excel | Seleccionar un bloque `DÍA` y pegar | Rutina |
| Texto / respuesta de una IA | `DIA: Pierna` + `Hack squat \| 3x8-12 \| RIR 2 \| 150s` | Rutina |
| Copia de seguridad de Gymapp (`.csv`) | Ajustes → Exporta una còpia | Restaura todos los datos |

Detalles del Excel que la app tiene en cuenta:
- Excel convierte «8-12» en la fecha 8 de diciembre: la app lo vuelve a leer como el rango 8–12.
- Cada serie puede tener un objetivo distinto (p. ej. 6-9, 6-9, 12-15) y su propio RIR.
- `x` = repeticiones libres; `60"` = serie por tiempo; `0` o vacío = serie no prescrita.
- La energía antes de entrenar, el esfuerzo al acabar y los comentarios se importan con cada entreno.
- La «DIVISIÓN SEMANAL» de la hoja de información da nombre a los días y fija las fechas (lunes, martes, jueves, sábado…).
- Si una semana no tiene fecha o repite la anterior, se usa la anterior + 7 días.
- No se importan días con fecha futura ni días de la última semana que sean una copia exacta de la anterior (plantilla todavía sin rellenar).
- Al importar el bloque siguiente, los días que ya tienen un entreno guardado **no se duplican**.

## 4. Compilar en un ordenador (opcional)

Solo si quieres modificar el código:
1. Instala **Android Studio** (versión Ladybug o posterior).
2. **File → Open** → elige la carpeta del proyecto. Android Studio descarga todo lo necesario.
3. Conecta el móvil con la depuración USB activada y pulsa ▶.
4. Pruebas: `./gradlew testDebugUnitTest`. APK: `./gradlew assembleDebug` (sale en `app/build/outputs/apk/debug/`).

## 5. Cómo está organizado el código

```
app/src/main/java/com/esnaipah/gymapp/
├── domain/          Lógica pura, sin Android (se prueba con JUnit)
│   ├── importer/    Lector .xlsx, formato de la entrenadora, texto/IA, emparejar ejercicios
│   ├── Calc.kt      Volumen, 1RM estimado (Epley + RIR), récords
│   ├── Progression.kt  Doble progresión
│   ├── Prefill.kt   Precarga de la última sesión
│   ├── Warmup.kt    Series de calentamiento
│   ├── Streak.kt    Racha semanal
│   └── AiPrompt.kt  Prompt para la IA y exportación a texto
├── data/            Room (base de datos), DataStore (ajustes), repositorio, copia CSV
├── timer/           Servicio del temporizador de descanso (notificación + vibración)
└── ui/              Pantallas Jetpack Compose (Hoy, Rutinas, Historial, Progreso, Entreno…)
```

- Base de datos **Room v1** con esquema exportado en `app/schemas`. Cada cambio futuro de esquema debe subir la versión y añadir una migración en `AppDatabase.MIGRATIONS`.
- Versiones fijadas en `gradle/libs.versions.toml` (AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.12.01, Room 2.6.1).
- Permisos: notificaciones (se piden con una explicación la primera vez que entrenas), servicio en primer plano para el descanso, vibración y *wakelock* solo mientras dura el descanso. **No** se usan alarmas exactas.

## 6. Casos de uso

| # | Caso de uso | Prioridad | Estado | Cómo lo resuelve |
|---|---|---|---|---|
| 1 | Seguir la rutina durante la sesión | Imprescindible | Cubierto | «Comença l'entrenament d'avui» elige el día siguiente; peso, reps y RIR precargados; marcar con un toque; el descanso arranca solo (configurable: automático, con un toque o desactivado); vibración y notificación con la pantalla apagada; cada toque se guarda al momento y el entreno se recupera si se cierra la app |
| 2 | Ver si estoy progresando | Importante | Cubierto | Progrés → ejercicio: gráfica de peso máximo, volumen o 1RM estimado; récords; últimas 30 sesiones con sus series |
| 3 | Cambiar un ejercicio sobre la marcha | Estaría bien | Cubierto | Menú del ejercicio → «Substitueix (només avui)»: propone primero el mismo grupo muscular; la rutina no cambia |
| 4 | Importar el bloque nuevo de la entrenadora | Imprescindible | Cubierto | Abrir el Excel con Gymapp → resumen → Importa; crea la rutina activa y el historial sin duplicar días |
| 5 | Enviar la semana a la entrenadora | Importante | Parcial | Historial → Compartir → CSV de los últimos 7 días, el último mes o todo (fecha, día, ejercicio, serie, objetivo, reps, kg, RIR, energía, esfuerzo, notas). Todavía no rellena su propio Excel |
| 6 | Generar el siguiente bloque con IA | Importante | Cubierto | «Genera amb IA»: preferencias + rutina actual + evolución de 8 semanas → copiar prompt → pegar la respuesta → importar |
| 7 | Registrar las sensaciones que pide la entrenadora | Importante | Cubierto | Energía 1–10 al empezar, esfuerzo 1–10 y notas al acabar, nota por ejercicio y RIR por serie |

## 7. Mejoras para una segunda versión

1. Rellenar directamente el Excel de la entrenadora con la semana hecha (caso 5 completo).
2. Superseries y circuitos.
3. Calculadora de discos para la barra.
4. Recordatorios de los días de entreno.
5. Sincronización con Health Connect (peso corporal y entrenos).
6. Generación con IA dentro de la app usando una clave de API propia.
7. Widget de la pantalla de inicio con el entreno de hoy.
8. Firmar una versión *release* con una clave privada (guardada como secreto de GitHub) y reducir el tamaño del APK.
