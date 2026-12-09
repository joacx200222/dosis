# dosis

[![tests](https://github.com/joacx200222/dosis/actions/workflows/tests.yml/badge.svg)](https://github.com/joacx200222/dosis/actions/workflows/tests.yml)
![Kotlin Multiplatform](https://img.shields.io/badge/Kotlin-Multiplatform-7F52FF)
![Platforms](https://img.shields.io/badge/Android%20%C2%B7%20Wear%20OS%20%C2%B7%20Web-3DDC84)
[![License: MIT](https://img.shields.io/badge/code-MIT-blue)](LICENSE)

> **EN:** Personal medication journal for Android (phone + tablet), Wear OS and the web, built with
> Kotlin Multiplatform. Before logging a dose it warns about interactions with everything in your
> cabinet and, always, with alcohol, tobacco, 25 recreational drugs, foods and supplements. Medicine
> search covers ~8,700 active ingredients and ~42,600 brands built from DDInter, FDA labels (openFDA),
> TripSit, DIGEMID (Peru), CIMA, INVIMA and RxNorm. Reminders use exact alarms, a full-screen "strong" alert and
> 30-minute follow-ups. Phone and watch sync over the Wear Data Layer; the watch has a tile and a
> complication with the next dose; the journal exports to PDF.

Diario personal de medicinas para **Android (celular y tableta)**, **Wear OS** y **web**.
Un solo núcleo en Kotlin Multiplatform; cada plataforma tiene su propia interfaz.

```mermaid
flowchart LR
  subgraph tools[tools/ · Python]
    S[(DDInter · openFDA · TripSit<br/>DIGEMID · CIMA · INVIMA · RxNorm)] --> B[build_interactions.py] --> T[interactions.tsv]
  end
  subgraph shared[shared · Kotlin Multiplatform]
    P[Parser + DrugLexicon] --> E[InteractionEngine]
    J[Journal] --> E
    R[ReminderPlanner]
  end
  T --> P
  shared --> A[Android<br/>celular + tableta]
  shared --> W[Wear OS<br/>tile + complicación]
  shared --> X[Web · Wasm<br/>IndexedDB]
  A -->|AlarmManager| N[Recordatorios]
  A <-->|Wear Data Layer| W
  A -->|PdfDocument| F[PDF]
```

## Capturas

Con datos de ejemplo (`DemoData.showcase`), no con un diario real.

| Hoy | ¿Qué tomaste? | Avisos | Ficha |
|---|---|---|---|
| ![Hoy](docs/screenshots/celular-hoy.png) | ![Búsqueda](docs/screenshots/celular-buscar.png) | ![Avisos](docs/screenshots/celular-avisos.png) | ![Ficha](docs/screenshots/celular-ficha.png) |

| Historial | Botiquín | Reloj |
|---|---|---|
| ![Historial](docs/screenshots/celular-historial.png) | ![Botiquín](docs/screenshots/celular-botiquin.png) | ![Reloj](docs/screenshots/reloj-registrar.png) |

**Tableta:** botiquín en dos paneles con la ficha al lado, e historial.

![Tableta, botiquín](docs/screenshots/tableta-botiquin.png)
![Tableta, historial](docs/screenshots/tableta-historial.png)

## Estructura

```
shared/      Núcleo común (Android, JVM y Wasm)
  model/         Medicine, Dose, Treatment, Schedule, Stock, PillAppearance
  interactions/  InteractionEngine + reglas de avisos
  schedule/      Cálculo de horarios y próxima toma
  search/        Sugerencias de "¿Qué tomaste?" (sin importar acentos)
  journal/       Estado del diario (registrar, botiquín, notas, ajustes) y fusión entre dispositivos
  export/        Informe para el médico (Android lo dibuja en PDF; la web lo imprime)
  ui/            Paleta risograph compartida
  data/          Carga del archivo de interacciones y nombres en español/marcas (DrugLexicon)
  demo/          Diarios de ejemplo (mockups y capturas: `DemoData.showcase`, 45 días)
sync/        Sincronización teléfono ↔ reloj (Wear Data Layer), compartida por las dos apps
androidApp/  Celular + tableta (Jetpack Compose, diseño adaptable a partir de 600 dp)
wearApp/     Reloj (Compose for Wear OS, Material 3) + tile + complicación
webApp/      Web (Compose Multiplatform → WebAssembly), diario guardado en IndexedDB
tools/       Scripts que descargan y arman los datos + tablas curadas (editables)
data/generated/interactions.tsv   Archivo que va dentro de las 3 apps (~2.4 MB; no se publica, ver data/README.md y NOTICE.md)
```

## Datos de interacciones

| Fuente | Qué aporta |
|---|---|
| **DDInter 2.0** (CSV, CC BY-NC-SA 4.0) | 160 mil pares medicamento–medicamento y 1,944 medicinas. También aporta alcohol (etanol), cafeína, nicotina, poppers, ketamina, GHB, óxido nitroso y hierbas, porque DDInter las trata como medicamentos. |
| **Fichas técnicas de la FDA** (openFDA, dominio público) | ~11 mil pares que las descargas de DDInter no traen (corazón, sistema nervioso, antibióticos…). Salen de la sección "Drug interactions" de las fichas de un solo principio activo: grave si la frase dice contraindicado, evitar, fatal, síndrome serotoninérgico, etc.; si no, moderada. Las frases que dicen que *no* hay interacción se descartan. Solo llenan huecos: si DDInter o la tabla propia tienen el par, mandan ellos. |
| **TripSit** (`combos.json`) | Combinaciones con drogas: MDMA, LSD, hongos, DMT, ketamina, GHB, 2C-x, NBOMe, opioides, benzodiacepinas, etc. Se cruzan con grupos de medicamentos (ISRS, IMAO, opioides, litio…) definidos en `tools/tripsit_classes.tsv`. |
| `tools/curated.tsv` | Tabla propia: toronja, lácteos, cafeína, tabaco, ayahuasca, poppers, San Pedro y suplementos. |
| `tools/curated_pairs.tsv` | Reglas entre grupos de medicamentos. Hacen falta porque las descargas públicas de DDInter solo traen los grupos ATC A, B, D, H, L, P, R y V, y faltan pares como sertralina + tramadol o sildenafilo + nitratos. |
| **CIMA (AEMPS, España)** | Lista ATC oficial con los nombres en español de los principios activos. Le pone nombre en español a ~1,300 medicinas de DDInter, suma ~2,300 medicinas que DDInter no trae (sin pares de interacción; salen como "al menos moderada") y registra las combinaciones (p. ej. "Valsartan, amlodipino e hidroclorotiazida") como un solo producto. |
| **DIGEMID (Perú)** | Registro sanitario completo (75,010 registros: vigentes, vencidos, cancelados y en reinscripción) con sus principios activos y código ATC, entregado por DIGEMID por solicitud de acceso a la información pública. Tiene prioridad sobre las demás fuentes de marcas. No se descarga solo: va a mano en `tools/raw/digemid/` (ver data/README.md). |
| **INVIMA (Colombia, datos.gov.co)** | Registro de medicamentos (vigentes, en renovación, vencidos y otros estados) con su principio activo y código ATC: la mayor fuente de marcas latinoamericanas. |
| **CIMA productos (España)** | 25,521 medicamentos autorizados con su principio activo. |
| **RxNorm (EE. UU., contenido prescribible, sin licencia)** | Principios activos y marcas de EE. UU. con sus ingredientes. Los nombres de EE. UU. (aspirin, albuterol, rifampin…) se unen a la medicina de DDInter (ácido acetilsalicílico, salbutamol, rifampicina…) para que sus marcas tengan avisos. |
| `tools/aliases_es.tsv` | Nombres y marcas escritos a mano (Apronax, Panadol, Augmentin, Buscapina Compositum…) y sinónimos peruanos (noradrenalina, anfebutamona…). Tienen prioridad sobre CIMA. |

"Ten en cuenta siempre" muestra **31 cosas** en cada medicina: alcohol, tabaco, 25 drogas, toronja, lácteos, cafeína y suplementos. Cada una aparece como mínimo en nivel moderado. Las que no tienen datos se juntan en una sola línea por grupo, para que la lista no sea eterna.

En total la búsqueda tiene **~8,700 principios activos y 42,642 marcas o productos** (11,839 de ellos combinaciones, que se registran como un solo producto con todos sus ingredientes). Los genéricos ("Ibuprofeno Cinfa 400 mg") cuentan como el propio principio activo, no como marca; los extractos para pruebas de alergia de RxNorm se dejan fuera. Las sales se unen a su medicina ("diclofenaco de sodio", "fosfato sódico de dexametasona", "resinato de codeína" → diclofenaco, dexametasona, codeína), para que sus marcas tengan avisos.

Para regenerar los datos (unos 2 GB de descarga, sobre todo las fichas de la FDA; quedan ~550 MB en `tools/raw/`):

```bash
python -I tools/fetch_raw.py                  # descarga todo en tools/raw/ (se puede reanudar)
python -I tools/build_interactions.py tools/raw data/generated/interactions.tsv
```

## Reglas de avisos (implementadas en `InteractionEngine`)

1. **Con tu botiquín:** la medicina se compara con *todas* las del botiquín, sin importar cuándo las tomaste. Se mantiene la gravedad real.
2. **Ten en cuenta siempre:** alcohol, cannabis, cocaína, tabaco, toronja, lácteos, cafeína y suplementos aparecen *siempre*, con nivel mínimo **moderada**.
3. **Sin datos:** igual se muestran como moderadas, con el texto "Sin datos específicos… por precaución". Una lista vacía nunca debe parecer "seguro".
4. Los avisos salen **al agregar una medicina nueva** y **justo después de registrar una toma de algo que no está en tu botiquín** ("Un momento para ti."), en todas las plataformas, con la opción de añadir una nota. Una toma de algo que ya está en tu botiquín se registra sin más (con Deshacer). Para revisarlos cuando quieras, están en la ficha de cada medicina. El historial no muestra avisos.

## Sincronización con el reloj

- El teléfono y el reloj guardan cada uno su copia del diario (`files/journal.json`), así el reloj funciona sin el teléfono cerca.
- Cuando están conectados, cada uno publica su diario completo en el Wear Data Layer (`/journal`, como Asset, sin límite de tamaño) y fusiona el del otro: se juntan todas las tomas y, si una medicina cambió en los dos, gana la copia más reciente (`updatedAt`). Fusionar dos veces no cambia nada, así que las copias convergen y se quedan quietas. Lo que se borra deja una marca con su hora, así que no vuelve cuando el otro dispositivo todavía lo tiene; "Deshacer" lo guarda de nuevo con una hora posterior y gana. Las existencias no se guardan como número: se calculan con el último conteo ("Tengo"), más lo repuesto y menos las tomas registradas después, así que una toma en el reloj y una reposición en el teléfono cuentan las dos.
- **Tile** del reloj: la próxima toma, cuántas tomaste hoy y un botón **Registrar**. **Complicación** para cualquier esfera: la hora de la próxima toma (corta) o la medicina y la hora (larga).
- Las dos apps tienen que estar firmadas con la misma clave (en depuración, la de esta máquina).

## Recordatorios (Android)

- **Dónde se configuran:** en Botiquín, en cada medicina, con **"+ Agregar recordatorio"**. Hay horarios diario, días específicos, cada X horas, cíclico y "cuando lo necesite". También eliges entre aviso suave o fuerte, si quieres que repita a los 30 min, y si el tratamiento tiene fecha de fin.
- **Aviso suave:** una notificación normal.
- **Aviso fuerte:** una alarma a pantalla completa sobre la pantalla de bloqueo. Suena por el canal de alarma, así que se oye aunque el teléfono esté en silencio, y deja de sonar sola a los 3 minutos.
- **Botones:** **Tomada**, **Posponer 10 min** y **Omitir**, en la notificación y en la alarma. El recordatorio solo dice qué toca y a qué hora (y si quedan pocas); los avisos de interacción están en la ficha de la medicina.
- **Repetición:** si a los 30 min la toma no está registrada (tomada u omitida), vuelve a avisar.
- **Reloj:** el Galaxy Watch muestra las notificaciones del teléfono con los mismos botones.
- **Cómo funciona por dentro:** siempre hay **una sola alarma** programada, la próxima. El plan se calcula en el núcleo compartido (`ReminderPlanner`) y se recalcula cada vez que cambia el diario, al reiniciar el teléfono o si cambia la hora.
- **Permisos:** si falta alguno, Hoy muestra la tarjeta amarilla "Activa tus recordatorios": notificaciones, alarmas exactas, pantalla completa y No molestar.
- **Guardado:** el diario se guarda en el teléfono, en `files/journal.json`. La app empieza vacía; los datos de ejemplo solo los usan la web y las pruebas.

## Cómo correrlo

Requiere el JDK de Android Studio y el SDK 36. Abre la carpeta en Android Studio o usa:

```bash
./gradlew :shared:jvmTest                     # pruebas del núcleo
./gradlew :androidApp:installDebug            # al S24 / Tab S11 por USB o Wi‑Fi
./gradlew :wearApp:installDebug               # al Watch4 (depuración por Wi‑Fi activada)
./gradlew :webApp:wasmJsBrowserDevelopmentRun # web en localhost
```

> En esta máquina, Gradle está configurado con 2 GB de memoria (`gradle.properties`) porque con 4 GB se cerraba.
> La compilación web *de producción* necesita una ruta corta (Windows limita las rutas a 260 caracteres); la de desarrollo funciona en cualquier ruta.

## Estado

| Parte | Estado |
|---|---|
| Núcleo: modelo, motor de interacciones, horarios, recordatorios, búsqueda, diario, fusión, informe | ✅ con 59 pruebas |
| Recordatorios en Android: suave, fuerte con alarma, repetir a los 30 min, posponer, editor de horarios | ✅ |
| Diario guardado en el teléfono y el reloj (JSON) y en la web (IndexedDB) | ✅ |
| Datos reales: DDInter + fichas FDA + TripSit + tablas propias, nombres en español y marcas | ✅ en las 3 apps |
| Android: Hoy, registro (avisos solo si la medicina es nueva o no está en el botiquín), Historial, Botiquín, Ajustes, bienvenida, diseño para tableta | ✅ |
| Constancia por medicina (7, 30 o 90 días) e Historial por mes o semana | ✅ celular, tableta y web |
| Apariencia de la pastilla (forma y tintas) | ✅ celular y web |
| Exportar PDF (botiquín, cumplimiento, tomas con o sin notas, interacciones) con vista previa y fechas Desde/Hasta | ✅ celular (PDF) y web (imprimir) |
| Clave secreta con código de recuperación y copia en Block Store; cifrado AES-GCM del diario | ✅ celular (la subida espera el proyecto de Supabase) |
| Bloqueo opcional: huella o clave del teléfono; clave propia en la web | ✅ apagado por defecto |
| Sincronización teléfono ↔ reloj (Wear Data Layer) | ✅ probada en emulador; falta probarla en el S24 + Watch4 |
| Wear OS: registrar desde recientes o por voz, avisos cortos, Hoy, tile, complicación con la próxima toma o anillo "2/3", recordatorios propios con Posponer 10 min | ✅ |
| Web: Historial (sin avisos), registro con avisos, Botiquín, Ajustes, bienvenida, datos de ejemplo | ✅ |
| Ícono propio (cápsula azul y blanca sobre rosa) en celular, reloj y favicon de la web | ✅ |
| Las notificaciones de una toma registrada en el otro equipo se borran solas | ✅ celular y reloj |

## Próximos pasos

1. **Probar en los equipos:** sincronización S24 ↔ Watch4, tile y complicación.
2. **Nube:** las claves ya están listas (clave secreta, código de recuperación, Block Store). Falta crear el proyecto de Supabase, poner `SUPABASE_URL` y `SUPABASE_ANON_KEY` en `local.properties` y conectar la subida y la bajada cifradas (también unirá la web con el teléfono). Antes de publicarla, consultar a un abogado por la Ley 29733 de datos personales.
3. **Pantallas que faltan:** nota con S Pen y desbloqueo.
4. **Diseño:** incluir la tipografía grotesca definitiva y unificar la interfaz de Android y la web en un módulo de Compose Multiplatform.
5. **Fase 2:** compartir la lista con Health Connect (API experimental, Android 16).

**Aviso:** dosis no reemplaza a un médico ni a un farmacéutico.
