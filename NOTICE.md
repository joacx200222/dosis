# Fuentes de datos y licencias

El código de dosis y las tablas en `tools/` (`aliases_es.tsv`, `curated.tsv`, `curated_pairs.tsv`,
`tripsit_classes.tsv`) son propios de este proyecto.

El archivo generado `data/generated/interactions.tsv` **no se publica en este repositorio**; se
construye localmente con `tools/build_interactions.py` a partir de estas fuentes:

| Fuente | Uso | Licencia / condiciones |
|---|---|---|
| [DDInter 2.0](https://ddinter2.scbdd.com/) (Xiong et al., Nucleic Acids Research) | Pares de interacción medicamento–medicamento | CC BY-NC-SA 4.0: atribución, uso no comercial, compartir igual |
| [openFDA](https://open.fda.gov/apis/drug/label/) – fichas técnicas (drug labels) | Pares de interacción que DDInter no trae, leídos de las secciones de interacciones y contraindicaciones | Dominio público (CC0); la FDA no respalda este uso |
| [TripSit drugs](https://github.com/TripSit/drugs) (`combos.json`) | Combinaciones con drogas recreativas | El repositorio no declara licencia |
| [CIMA – AEMPS](https://cima.aemps.es/) | Nombres oficiales en español (ATC) y productos autorizados en España | Condiciones de reutilización de la AEMPS, con atribución |
| [DIGEMID – Minsa (Perú)](https://www.digemid.minsa.gob.pe/) | Registro sanitario de productos farmacéuticos (marcas peruanas y sus principios activos) | Información pública entregada por DIGEMID mediante solicitud de acceso a la información pública (Ley 27806); no es un conjunto de datos abiertos, por eso el archivo no va en el repositorio |
| [INVIMA – datos.gov.co](https://www.datos.gov.co/) | Código Único de Medicamentos (Colombia) | Datos abiertos del Gobierno de Colombia |
| [RxNorm – NLM](https://www.nlm.nih.gov/research/umls/rxnorm/) | Contenido prescribible (sin licencia UMLS) | Dominio público / sin licencia requerida para este subconjunto |

## Tipografía e íconos

| Recurso | Uso | Licencia |
|---|---|---|
| [Inter](https://rsms.me/inter/) (Rasmus Andersson) | Tipografía de la app Android y la web; pesos estáticos recortados en `fonts/res/font` con `tools/make_fonts.py` | SIL Open Font License 1.1 (`fonts/OFL.txt`) |
| [Lucide](https://lucide.dev/) | Íconos de navegación (sun, calendar-days, pill, settings-2, arrow-left) en `LucideIcons.kt` | ISC |

**Aviso:** dosis es un diario personal y no reemplaza a un médico ni a un farmacéutico. Los avisos
de interacción son una referencia general y pueden estar incompletos.
