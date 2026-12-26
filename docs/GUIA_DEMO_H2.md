# Guía de demostración H2 — SIGI Certificados

Esta guía ejecuta la demostración local con datos sintéticos. No necesita
Oracle, Docker, WSO2 ni credenciales institucionales.

## A. Requisitos

- **Java JDK 17**. Spring Boot 3.3.4 y el Gradle Wrapper del proyecto usan Java
  17. Comprueba con `java -version`.
- **Node.js 20.9 o posterior de la línea 20** y npm incluido. Angular CLI 17.3.17
  y TypeScript 5.2.2 están fijados por el proyecto y su archivo lock.
- **Git** para clonar el repositorio. Internet durante la primera ejecución
  para descargar Gradle y las dependencias Maven/npm.
- Navegador moderno.

Angular 17 no declara compatibilidad oficial con Node 24. Para evitar diferencias
entre equipos, usa Node 20. La línea Node 20 ya no recibe soporte de seguridad;
este requisito es para reproducir el prototipo, no una recomendación para
producción.

## B. Clonar y arrancar

Cuando el propietario comparta la URL del repositorio:

```bash
git clone <URL-del-repositorio>
cd <carpeta-clonada>
```

Sustituye ambos marcadores por la URL y carpeta reales; aún no hay un remoto
configurado en esta copia. Si el repositorio es privado, primero el propietario
debe invitarte como colaborador. En la primera ejecución, Gradle y npm requieren
conexión a internet; `--offline` solo sirve después de descargar dependencias.

**Terminal 1 — backend** (desde la raíz clonada):

```bash
cd backend
bash ./gradlew --no-daemon syntheticPdfDemo
```

El Wrapper es Gradle 8.10. Se invoca con `bash` porque el archivo `gradlew` del
repositorio no tiene el bit ejecutable. En Windows:

```powershell
cd backend
.\gradlew.bat --no-daemon syntheticPdfDemo
```

El comando compila el host de demostración y usa H2 en memoria; no inicia el
host normal que requiere configuración Oracle.

**Terminal 2 — frontend**:

```bash
cd frontend
npm ci
npm start -- --configuration=synthetic-pdf
```

Abre **http://127.0.0.1:14206/#/login**. El proxy de esta configuración envía
`/api/v1.0` al backend local en `127.0.0.1:18086`.

Para detener la demostración, pulsa `Ctrl+C` en cada terminal y espera el cierre
del servidor. El cierre del backend destruye la base H2 temporal.

## C. Flujo interno directo — entrega del tutor 1/2

En el proyecto **original** `sigi-certificados`, el recorrido H2 actual es:
**Mi portafolio → Seleccionar participaciones → Generar certificado → vista previa → Descargar PDF**.
La copia independiente `sigi-certificados-h2-demo` no se actualizó en esta entrega.

1. Inicia el backend con `syntheticPdfDemo` y Angular con `synthetic-pdf`, como
   se indica arriba. Si ya tienes servicios abiertos, no los cierres mientras
   los uses: el código backend nuevo requiere un arranque posterior que tú
   controles y que restablecerá H2.
2. Entra como **Carlos Andrade Vega — Docente · H2 sintético** (`docente-carlos`), sin contraseña.
3. Abre **Mi portafolio**. Verás 11 participaciones; cada fila muestra nombre,
   categoría, funciones, período y estado. **Ver detalle** conserva las fichas,
   los datos específicos y los proyectos vinculados.
4. Marca las casillas de una de estas variantes y pulsa **Generar certificado**:
   se abre la **vista previa del PDF** en un diálogo con visor embebido. La vista
   previa no emite el certificado; pulsa **Descargar PDF** para emitirlo y obtener
   la versión final con el identificador, la constancia visual de firma del
   Director de Investigación y la imagen de firma adjunta.

   | Variante | Participaciones | Resultado |
   |---|---|---|
   | Un proyecto | **8111** — Proyecto cerrado de demostracion | Un PDF A4 de una página con tabla ejecutiva, función Coordinador y **Cerrado (CERRADO)**. |
   | Varias actividades | **8104** libro, **8108** publicación, **8109** grupo | Un PDF con una sola tabla de 3 registros. La publicación muestra sus dos proyectos y sus estados; el libro no inventa proyectos. |
   | Mixta | **8105** proyecto + **8104** libro | Un PDF con una tabla de 2 registros, incluido **En ejecución (EN_EJECUCION)** del proyecto. |

   También puedes seleccionar **8105 + 8111** para dos proyectos distintos.
5. Usa **Limpiar selección** entre variantes. La selección se conserva al
   cambiar filtros o página, y puedes quitar elementos individualmente.
6. Cierra la vista previa sin descargar y repite **Generar certificado** con la
   misma selección: al descargar recuperas el mismo identificador, fecha y
   contenido, sin otro certificado. El orden no importa, incluso al volver a
   iniciar sesión. Una selección distinta crea otro documento, aunque comparta
   algún elemento.

No hay solicitud previa ni confirmación administrativa en este recorrido.
La acción queda deshabilitada sin selección y durante el envío. Máximo 50
participaciones distintas, propias y autorizadas. El PDF usa `research-demo-v6`:
un párrafo de certificación con el docente y su departamento, una tabla ejecutiva
de registros, totales por tipo, un mismo identificador en todas sus páginas y
aviso **SIN VALIDEZ INSTITUCIONAL**. La vista previa muestra «VISTA PREVIA» y el
marcador de firma pendiente; la descarga incluye la imagen sintética de firma.
No se exige proyecto liquidado: las reglas de elegibilidad institucionales siguen
pendientes.

Las solicitudes históricas y sus endpoints siguen intactos, pero no aparecen
como paso de este nuevo recorrido. El flujo externo también usa `research-demo-v6`.
Detalles técnicos, pruebas y archivos: [entrega del tutor 1](tesis/entrega_tutor_1_h2.md).

## D. Flujo externo completo

El exdocente **no inicia sesión**; no existe alias para la persona 7701.

1. Inicia sesión como **Andrea Salazar Mora — Analista · H2 sintético**
   (`analista-uno`), sin contraseña. Abre **Registrar caso externo**.
2. Usa la identificación **`SYNTHETIC-EXT-1`** y consulta al solicitante.
   Comprueba que el resultado sea **Andrés Esteban Sánchez Herrera**, persona **7701**.
3. Completa el remitente con un correo ficticio terminado en `.test`, una fecha
   local no futura, asunto y resumen sintéticos. La fecha no puede superar la
   fecha y hora actuales y el botón de registro permanece deshabilitado mientras
   haya campos inválidos. Selecciona solo las participaciones **8301, 8302 y 8303**,
   pulsa **Registrar caso** y **Confirmar registro** en el modal. Anota el ID del
   caso; no dependas de un ID fijo.
4. Pulsa **Listo → Atender caso**, o entra desde **Mis casos asignados**.
   El estado inicial es **ASIGNADO** y tú eres el analista responsable.
5. Pulsa **Iniciar atención**: el caso pasa a **EN_REVISION**.
6. En la solicitud **8301**, abre la revisión, selecciona **EMITIR** y confirma.
   Queda **APROBADA / pendiente de firma**: todavía no hay PDF.
7. En **8302**, selecciona **OBSERVAR**, escribe un motivo y confirma.
8. En **8303**, selecciona **NO_EMITIR**, escribe un motivo y confirma.
   El caso sigue **EN_REVISION**. No puedes cerrarlo con solicitudes observadas
   o pendientes de firma.
9. Como el **mismo analista**, registra una aclaración para 8302 con referencia
   y resumen sintéticos. Consulta el historial y confirma **EMITIR** en la
   segunda revisión: también queda **APROBADA**. No se borra el motivo original.
10. Sal y entra como **Patricia Cevallos Núñez — Directora de Investigación · H2 sintético**
    (`director-demo`). En el menú **Dirección**, abre **Resumen de investigación**:
    total **8** proyectos, finalizados **4**, en ejecución **4**, cinco departamentos:
    **Computación (2), Mecánica (2), Eléctrica (2), Seguridad (1) y Exactas (1)**.
    La dona muestra cantidades y porcentajes: 25 % para cada departamento con
    dos proyectos y 12,5 % para cada uno con un proyecto (100 % en total).
    Además, el panel muestra **producción por tipo** (proyectos, libros,
    publicaciones, grupos y redes) con indicadores de cobertura (Q1–Q2, DOI,
    ISBN, activos), una **tabla de producción por departamento** y las
    distribuciones de **publicaciones por año y por cuartil**.
    El proyecto adicional 8811 está EN_EJECUCION; EN_CIERRE sigue soportado,
    pero no se utiliza en este fixture de presentación.
    Estos datos se cargan al iniciar el laboratorio H2; no se actualizan servicios
    ya abiertos ni se modifican las participaciones o certificados anteriores.
    Luego abre **Pendientes de firma** y pulsa **Revisar y firmar**: el diálogo
    muestra los datos del caso, del solicitante, de la participación y el historial
    de revisiones, junto con la vista previa del certificado sin firma adjunta.
    Tras revisarlo, pulsa **Confirmar firma simulada → Listo** para cada solicitud.
    El director ya no registra correos, asigna casos ni actúa como analista.
11. Vuelve como `analista-uno`, abre el caso y pulsa **Actualizar**.
    8301 y 8302 están **EMITIDA** y ofrecen **Vista previa y descarga**: revisa
    el PDF en el visor embebido y pulsa **Descargar PDF** para obtener la versión
    final con la imagen de firma. En sus historiales aparece quién confirmó la
    firma simulada y cuándo.
    Pulsa **Cerrar caso → Confirmar cierre**: pasa a **CERRADO**, con fecha.
12. En el detalle deben verse tres solicitudes: 8301 **EMITIDA**, 8302
     **EMITIDA** y 8303 **DENEGADA** (resolución `NO_EMITIR`). El historial
     contiene cuatro revisiones: una para 8301, dos para 8302 y una para 8303.
     Hay dos certificados/PDF externos, para 8301 y 8302. Ambos PDF y los
     historiales siguen disponibles después del cierre.

8301–8303 son **IDs de participación**, no IDs fijos de solicitud. Usa los números
de solicitud/caso que devuelve tu ejecución. La firma es solo una confirmación
técnica H2: la imagen adjunta al PDF es un recurso sintético de demostración,
no una firma electrónica criptográfica, y no otorga validez institucional.
[Informe y pruebas de la entrega 2](tesis/entrega_tutor_2_h2.md).

`recepcion-demo` fue retirado; no lo selecciones. Las identidades y permisos
están limitados a esta demostración H2.

## Notificaciones de firma — director y analista

En el laboratorio actualizado, abre dos sesiones independientes (perfiles
separados o ventana normal y privada), no dos pestañas que compartan cookies.
`analista-uno` registra, inicia atención y confirma EMITIR; `director-demo`
recibe un aviso en la campana junto al cambio de tema, normalmente en unos
15 segundos. **Ir a firmas pendientes** abre la bandeja existente.

Después de confirmar la firma, desaparece el pendiente del director y el
analista recibe la confirmación sin recargar. **Abrir caso** permite descargar
el PDF; **Marcar como leído** retira ese aviso y actualiza el contador.
El director no puede descartar una firma pendiente marcándola como leída.
No hay avisos de casos ajenos ni campana para docentes.

La lectura se conserva por usuario mientras H2 siga activa. No se reiniciaron
servicios: el nuevo ensamblaje se activa en el próximo arranque manual.
[Implementación, límites y pruebas](tesis/notificaciones_h2.md).

## E. Advertencias y solución de problemas

- Todos los registros del laboratorio son sintéticos. No usar identificaciones,
  direcciones de correo ni documentos de personas reales.
- H2 vive solo mientras corre el backend. Al detenerlo o reiniciarlo se pierden
  los casos, solicitudes y certificados creados; el fixture vuelve a su estado
  inicial.
- No se envían correos. Los PDF son vistas previas académicas sin firma
  institucional y **no son certificados oficiales**.
- La autenticación de esta configuración es mock; no uses WSO2. Sin embargo,
  el `environment.ts` que hereda el build actual contiene URLs institucionales
  y un identificador público de cliente. Antes de publicar el código, el
  responsable debe decidir si reemplaza esos valores por configuración
  sintética. No son credenciales secretas, pero pueden revelar integraciones
  institucionales.
- No conectes esta guía a Oracle ni ejecutes scripts de `database/4c/` o
  `database/referencia/`.
- **Error de toolchain Java:** instala JDK 17 y verifica que `java -version`
  use esa versión. Gradle puede fallar si solo encuentra otra versión.
- **No se puede conectar Angular:** confirma que el backend inició sin errores
  en el puerto 18086 y que usaste `--configuration=synthetic-pdf`.
- **Puerto ocupado:** no cierres procesos ajenos. Identifica primero qué
  aplicación está usando 18086 o 14206 y detén solo un proceso tuyo.
- **Error de `npm ci`:** comprueba Node 20 y vuelve a ejecutar `npm ci` desde
  `frontend/`; no uses `npm install` para ignorar el archivo lock.
- **No aparece una identidad o permiso esperado:** comprueba la configuración
  `synthetic-pdf`, recarga la aplicación y vuelve a iniciar sesión con el alias
  indicado.
