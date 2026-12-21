# Validación operativa Oracle 4C — hitos acreditados y consultas posteriores

**Estado vigente: B/C/D acreditadas; hito E completado y cerrado con la solicitud Oracle 21.** Un único POST real desde Angular creó la solicitud para persona 11 / participación 8, `REGISTRADA`, `ID_CASO NULL`, HTTP 201, mediante REGISTRAR_INTERNA y COMMIT del servicio. Otras conexiones RO/REG acreditaron la persistencia después de reiniciar solo Spring Boot en lectura. Cierre `2026-12-04T08:58:33.378705Z`: RO/REG LOCKED/NONE y cero sesiones. **No repetir E ni volver a crear sobre 11/8.**

La comprobación HTTP adicional después del reinicio quedó sin ejecutar por el nombre local Python `http`; no debe confundirse con la persistencia JDBC, que sí se acreditó. Su versión corregida `database/4c/client/post_restart_http.py` usa `send_http` y pasó cinco pruebas con transporte doble, sin sockets ni Oracle. Los originales `E-result.json` y `E-functional.json` con `success=false` se conservan, no se reemplazan por el resultado de las pruebas offline. Véase el [informe único, secciones 12 y 13](../../informe_4c_primer_registro_persistente.md).

La primera lectura de fichas terminó parcial por una carrera del diálogo y conserva `success=false` (sección 8). **Una nueva aprobación posterior permitió verificar satisfactoriamente la corrección y «Mis certificados emitidos» contra Oracle**, con paginación, correspondencia RO, reapertura, recarga y logout. Último cierre `2026-12-04T16:19:40.344189Z`: RO/REG LOCKED/NONE, cero sesiones y todos los procesos/pools cerrados, sin recuperación (sección 10). Después se avanzó solo offline hacia PDF: plantilla técnica (sección 11) y generación Spring Boot/descarga Angular exclusivamente H2 sintético (sección 12). Este documento no autoriza conexiones adicionales, desbloqueos, escritura, emisión o PDF real. Los modos `sigi4cDemo`/`syntheticPdfDemo` son únicamente H2.

### Antecedentes históricos

Los estados NO-GO y pendientes descritos a continuación pertenecen a sus respectivas fases/fechas. No sustituyen el cierre acreditado anterior ni son instrucciones para repetir las pruebas ya superadas.

**Revisión offline 4C-OPS-A:** véase [informe y secuencias separadas B/C](../../informe_4c_ops_a.md). La revisión técnica está realizada, pero **A no puede cerrarse administrativamente y B sigue en NO-GO** por las confirmaciones/autorizaciones externas pendientes. No se ejecutaron las ventanas de conexión.

**Inspección administrativa 4C-OPS-A2 realizada con autorización explícita:** véase [evidencia actual y decisiones pendientes](../../informe_4c_ops_a2.md). Se consultó solo root por autenticación local de SO y metadatos de SIGI4C, sin sesiones RO/REG ni XEPDB1. Identidad/grants coinciden; Docker publica `127.0.0.1:1521` y `sigi4c` corresponde a SIGI4C. RO/REG siguen `LOCKED/NONE`. **A permanece sin cierre y B en NO-GO**: faltan decisión de transporte, aprobación del endpoint, provisión protegida autorizada, límites/recuperación y tratamiento de PUBLIC. A2 no autoriza desbloqueos ni valida sesiones de aplicación.

**Hito 1 / intento 4C-OPS-BCD:** el responsable autorizó expresamente B/C/D de lectura, TCP local, tratamiento de PUBLIC y provisión/restitución temporal, en ventana de 60 minutos registrada el 2026-12-03. Véase [resultado del intento](../../informe_4c_ops_bcd.md). B se detuvo en `PASSWORD SIGI4C_RO` con ORA-00988: el generador temporal produjo 45 bytes, por encima del máximo Oracle 21c de 30. No se abrió sesión RO, no se desbloqueó la cuenta y no se iniciaron C/D. Cierre confirmado: RO/REG `LOCKED/NONE`, OWNER/IDENTITY sin cambios y cero sesiones del laboratorio. No reintentar automáticamente: corregir/validar offline la política de longitud y obtener una reanudación expresa con período vigente. La autorización local de TCP/PUBLIC de ese intento no debe confundirse con una prueba funcional ni con autorización E.

**Reintento posterior:** generador corregido a 25 bytes ASCII alfanuméricos; 10.000 muestras, 24 rechazos y dos guardas previas verificados offline antes de pedir autorización. Con nueva aceptación del usuario y ventana `13:10:44–14:10:44 UTC` del 2026-12-03, `PASSWORD SIGI4C_RO` volvió a devolver ORA-00988. **No se superó la provisión, no hubo login RO y no se iniciaron C/D.** La longitud incompatible anterior no era explicación suficiente: la causa adicional no está demostrada. RO/REG quedaron `LOCKED/NONE`, cero sesiones. Véase el [informe de reintento](../../informe_4c_ops_bcd_reintento.md). Parar y diagnosticar acotadamente el paso de provisión con autorización específica; no volver a cambiar contraseña/canal o iniciar B/C/D automáticamente.

**Diagnóstico offline de provisión:** [informe complementario](../../informe_4c_ops_ora_00988_diagnostico.md). Oracle documenta dos respuestas para PASSWORD de otra cuenta modificada por DBA; no faltaba una tercera respuesta comprobada. La conversión de schema-only se preparó explícitamente con `ALTER USER ... IDENTIFIED BY`, en memoria y por stdin privado de una sesión administrativa **OS/bequeath**, nunca mediante el TCP de laboratorio sin cifrado. Requiere revisar exposición en trazas/auditoría y **nueva autorización del método**, primero solo RO. Pasaron 32 pruebas offline, sin Docker/Oracle; no acreditan conversión real ni eliminan la hipótesis pendiente sobre el error anterior. C/D/E continúan sin ejecutar.

**Prueba RO aislada posterior, autorizada:** ventana `2026-12-03 13:48:29–14:03:29 UTC`, detenida antes de cualquier modificación porque `SYS_CONTEXT('USERENV','NETWORK_PROTOCOL')` devolvió `NULL` y la guarda exigía `beq` (ORA-01476 de la guarda). No se generó/envió secreto, no se ejecutó ALTER USER y hubo cero intentos RO. Cierre solo por lecturas a las `13:50:58 UTC`: cuentas en sus estados originales y cero sesiones. Véase la sección 9 del informe complementario. No relajar la guarda ni aceptar NULL como prueba de canal: primero diagnosticar por lectura un indicador fiable y completar la revisión de exposición, con alcance autorizado. Sin continuación C/D/HTTP/Angular/E.

**Diagnóstico local autorizado, cerrado:** ventana exclusivamente de lectura `2026-12-03 17:10:10–17:20:10 UTC`, último cierre `17:17:40 UTC`. La sesión SID/SERIAL# `282/45456` mantuvo `NETWORK_PROTOCOL=NULL`, pero se correlacionaron el adaptador Bequeath, servidor dedicado hijo directo de SQL*Plus, mismos espacios/UID y dos pipes de inodos compartidos con extremos complementarios, sin sockets ni lecturas fallidas. No hizo falta root. No se modificaron cuentas ni se intentó RO/REG. **La causa del bloqueo era una exigencia no acreditada del literal `beq`; NULL no es una autorización.** Se preparó una política candidata y componente SQL con **35 pruebas offline**, más las **32 anteriores**; la integración en transporte bifásico de la misma sesión viva está pendiente. No basta con cambiar una condición SQL en el lote antiguo. Auditoría: modo mixto, `ORA_SECURECONFIG` activa para todos, incluye `ALTER USER`; no prometer ausencia de registro por `audit_trail=NONE`. Véase la sección 11 del [informe complementario](../../informe_4c_ops_ora_00988_diagnostico.md). Siguiente: integración/pruebas offline y nueva autorización RO con riesgo residual explícito. RO/REG `LOCKED/NONE`, OWNER `LOCKED/PASSWORD`, IDENTITY `LOCKED/NONE`, cero sesiones de laboratorio. C/D/E no autorizadas por esta inspección.

## 1. Condiciones y responsables

Separar y registrar las siguientes autorizaciones, con responsable, alcance, horario, evidencia y criterio de cierre:

| Ventana | Alcance permitido |
|---|---|
| A — revisión offline | Evidencias, código, configuración, transporte y plan de recuperación. Sin conexiones de aplicación. |
| B — RO | Sesión temporal de `SIGI4C_RO`, identidad y lecturas autorizadas. Sin REG ni escrituras. |
| C — REG por lectura | Sesión temporal de `SIGI4C_REG`, vistas y catálogo del procedimiento. Sin invocarlo. |
| D — acreditación conjunta | Ambas cuentas disponibles durante un intervalo aprobado, preparación integral no-web y cierre completo. HTTP de lectura solo con autorización adicional expresa; nunca altas con esa autorización. |
| E — escritura sintética | Procedimiento/transacciones con participaciones sintéticas explícitamente aprobadas. Autorización independiente; no incluida en D. |

Los cambios de estado de cuentas corresponden al DBA, mediante su procedimiento aprobado. Este documento no proporciona comandos de desbloqueo, cambios de contraseña, grants, DDL o limpieza automática.

Una marca de configuración no reemplaza la autorización administrativa. La referencia de autorización debe apuntar a un registro real revisado; no generar un identificador ficticio para permitir el arranque.

## 2. Ventana A: revisión de evidencia y configuración

1. Revisar [instalación 4C](instalacion_esquema_4c.md), V2, interfaces/procedimiento de `database/4c/`, código de guardas y el informe 06G.
2. Distinguir evidencia archivada de resultados informados: el esquema, interfaces y fixture fueron reportados completos; existen registros de reparación/bloqueo/auditoría. No asumir que eso acredita las sesiones runtime actuales.
3. La captura actual de `PUBLIC` no sustituye la captura previa al DDL que no se localizó. Resolver el tratamiento de esa evidencia pendiente con el responsable; no declararla recuperada mediante un inventario nuevo.
4. Corroborar por un canal administrativo independiente la PDB `SIGI4C`, servicio `sigi4c`, DBID/GUID y relación con CDB/servicio. Comparar con los valores ya fijados en `Sigi4cConnectionGuard`, sin aprender la identidad esperada de la conexión que se pretende aceptar.
5. El destino solicitado y la autorización independiente de host/puerto/servicio deben provenir de configuración revisada. No derivar la aprobación de la propia URL ni usar defaults o aliases históricos.
6. Confirmar que la composición no carga `CertificatesApplication`, repositorios/mappings de `TESIS_ESPE`, datasource histórico, JPA global ni componentes WSO2. La bandera operativa está prohibida en el host habitual.
7. Revisar autenticación de laboratorio: únicamente Mock local, alias del servidor aprobados y sin reutilizar los IDs H2 como si fueran IDs Oracle. WSO2–`PERSONA` sigue sin contrato aprobado.
8. Registrar herramientas/versiones y el paquete de código probado. Revisar logs y evitar perfiles de cliente que ejecuten SQL implícito al conectar.

### Destino, red y transporte

- Autorizar por separado nombre/dirección, puerto, resolución DNS/hosts, listener, servicio, controles de salida y alcance de red. No se selecciona aquí ningún host o puerto real.
- La política actual solo acepta Thin TCP canónico. **No implementa TCPS/TLS** y rechaza parámetros/descriptores alternativos. Si se exige TLS, hay un bloqueo técnico: preparar y probar esa ampliación en otro incremento antes de conectar. No ocultarlo con una bandera de “transporte aprobado”.
- La guarda PDB posterior no protege por sí sola contra interceptación, DNS comprometido o un destino clonado/malicioso que presente datos de identidad.
- Definir límites de conexión/login/socket del driver, cancelación y recuperación de red con valores aprobados. 06H exige cuatro límites positivos, sin defaults operativos, para el host nuevo: conexión TCP y outbound en milisegundos, login en segundos y lectura en milisegundos. Se aplican como propiedades fijas del driver a ambos pools antes de conectar. No se admiten mapas JDBC arbitrarios.
- Los timeouts de lectura/socket no son un plazo absoluto de ejecución SQL ni demuestran rollback. Los de sentencias tampoco prueban por sí solos que la cancelación del driver haya concluido. Verificar unidades/comportamiento del driver desplegado y restricciones de red; el ensayo local solo prueba que las opciones se configuran.

### Credenciales

- RO y REG son cuentas diferentes de la misma PDB. OWNER no debe convertirse en credencial de aplicación.
- Obtener secretos mediante el canal aprobado, sin argumentos de proceso, Git, capturas, logs o ficheros versionados. No reutilizar valores de tests.
- No cambiar contraseñas ni modos de autenticación automáticamente. La última evidencia dejó cuentas bloqueadas; cualquier habilitación exige verificar primero su estado real.

## 3. Ventana B: RO temporal, si se aprueba

1. El DBA acredita el destino antes de modificar el estado de RO. Desbloqueo/autenticación temporal solo mediante el procedimiento autorizado.
2. Abrir una sesión RO al destino aprobado; contrastar usuario/esquema, ausencia de proxy, servicio, PDB, identidad certificada y modo de apertura con la guarda existente.
3. Verificar `CREATE SESSION`, ausencia de roles y privilegios no aprobados, grants directos `READ`, ausencia de delegación y de accesos históricos.
4. Verificar la vista de identidad y los objetos RO: `PERSONA`, `ROL`, `PERSONA_ROL`, las nueve tablas de investigación y `V_RO_SOLICITUD_INTERNA`.
5. Revisar disponibilidad, tipos/columnas V2 y dependencias locales mediante los verificadores de lectura existentes y evidencia del DBA. Un `SELECT ... WHERE 1=0` no acredita integridad de datos ni todo el DDL.
6. Si se autoriza consulta de datos sintéticos, probar identidad, roles y las cinco categorías con los IDs aprobados de **esa PDB**, sin consultar datos históricos.
7. Cerrar clientes y cualquier pool antes de finalizar la ventana. Verificar ausencia de sesiones de aplicación residuales mediante el canal administrativo aprobado.
8. Bloquear nuevamente RO cuando corresponda y registrar resultado, sin inferir que bloquear la cuenta termina sesiones que ya estaban abiertas.

Ante guarda fallida, permisos insuficientes/excesivos, objetos inválidos, identidad inesperada o necesidad de grants adicionales: detenerse. No ampliar permisos para forzar un resultado satisfactorio.

**Alcance del verificador SQL existente:** `verify-ro.sql`/`verify-reg.sql` comprueban destino y lecturas básicas, rechazan tres roles administrativos y enumeran los demás; no acreditan por sí solos cero roles, matriz completa de grants, columnas o firma/cuerpo del procedimiento. Terminan con `EXIT SUCCESS ROLLBACK`. Completar la revisión de catálogo antes de ese cierre en la misma sesión acreditada y con evidencia DBA, conforme al informe OPS-A. La acreditación Java integral abre ambas cuentas y no debe usarse para sustituir B/C aisladas.

## 4. Ventana C: REG por lectura, si se aprueba

1. Habilitación temporal controlada por el DBA, sin activar el host HTTP.
2. Acreditar la identidad específica `SIGI4C_REG`, el esquema y la misma PDB/servicio que RO. No usar otra PDB para el escritor.
3. Verificar únicamente los accesos previstos: `READ` sobre identidad y vistas `V_REG_PARTICIPACION`/`V_REG_SOLICITUD_PREVIA`; `EXECUTE` sobre `REGISTRAR_INTERNA`; sin DML directo sobre tablas.
4. Consultar metadatos de validez, `AUTHID DEFINER` y firma de dos parámetros `IN NUMBER`, `P_PERSONA` y `P_PARTICIPACION`, sin argumentos opcionales/sobrecargas inesperadas.
5. El DBA debe contrastar cuerpo/dependencias efectivos con el artefacto aprobado: mismo nombre y firma no prueban que el cuerpo siga intacto ni que carezca de commits u otros efectos.
6. **No invocar el procedimiento**, ni siquiera con IDs inexistentes “para probar EXECUTE”. El privilegio y la firma se comprueban por catálogo.
7. Cerrar clientes/pools, verificar sesiones residuales y bloquear nuevamente según la ventana.

## 5. Ventana D: acreditación integral no-web

Solo después de B y C satisfactorias, autorizar conjuntamente el intervalo en que ambas cuentas estarán disponibles. No reutilizar una acreditación de otra sesión como sustituto de la guarda por préstamo.

La API no-web `Sigi4cOperationalPreparation.prepare(...)` exige configuración completa y:

1. Toma un snapshot de las propiedades autorizadas.
2. Valida modo y destino antes de acceder a credenciales/crear pools.
3. Usa los wrappers protegidos de RO y REG; sus guardas verifican cada conexión entregada.
4. Verifica por lectura sesiones, grants, objetos y procedimiento, terminando con rollback.
5. Construye los cuatro ensamblajes y devuelve una unidad únicamente si todos terminan.
6. Ante cualquier fallo, no devuelve servicios y cierra recursos.

**06H implementa esa continuidad pre-web:** `Sigi4cOperationalHttpHost` acredita primero, valida que los alias aprobados existen en ese origen y solo después crea su contexto MVC explícito. No utiliza `ApplicationRunner`, escaneo histórico o JPA global. Un filtro cierra toda la API con `503` durante el arranque, antes de que la orquestación autorice peticiones.

El resultado local de 06H no acredita Oracle real. Mantener el siguiente punto formal de decisión antes de cualquier intento de conexión:

| Decisión | Condición |
|---|---|
| **GO para B/C** | Destino, red/transporte, autenticación del servidor o riesgo residual expresamente aceptado por la autoridad competente, credenciales, permisos y ventana de lectura documentados. Sin HTTP ni invocación del procedimiento. |
| **GO para D** | B y C satisfactorias y autorización conjunta de acreditación. No habilita por sí sola HTTP. |
| **GO para HTTP de lectura** | D y revisión de los alias, registro HTTP independiente, caducidad vigente y todas las condiciones anteriores satisfechas. No publica el POST. |
| **GO para E/HTTP de registro** | Autorización de escritura independiente, datos sintéticos concretos, alcance y caducidad compatibles. Se requiere una nueva invocación con esa autorización; no hay activación en caliente. |
| **NO-GO** | Cualquier condición desconocida, vencida, no aprobada o incompatible. TLS requerido con la implementación TCP actual es siempre NO-GO, aunque existan otros permisos. |

Al cierre de 06H, el estado para una primera conexión real era **NO-GO**: sus pruebas no aportaban registros administrativos reales ni decidían la política institucional de transporte. La ejecución autorizada posterior B/C y HTTP Oracle se recoge en el informe enlazado al inicio; su ventana ya cerrada no constituye GO para nuevos intentos.

### Invocación futura del host, solo después de GO

La tarea siguiente **no fue ejecutada con configuración operativa** en 06H:

```bash
# FUTURO: solo con el entorno protegido revisado y las ventanas/autorizaciones correspondientes.
# No pasar contraseñas en argumentos.
bash ./gradlew sigi4cOperationalLab --offline --args='--start-approved-sigi4c-lab'
```

No usar esta tarea para la primera comprobación RO aislada: prepara RO y REG integralmente. B y C siguen siendo verificaciones separadas con los clientes/verificadores autorizados; no se abre HTTP para “averiguar si conecta”.

Además de las propiedades no-web de 06G, el entorno del proceso debe contener:

- `sigi4c.operational.http.enabled=true`, `server.port` explícito y `server.address=127.0.0.1`.
- Solo perfil `mock`, modo local y cabeceras reenviadas deshabilitadas.
- `sigi4c.operational.http.transport`: resultado del análisis externo. `UNREVIEWED` y `TLS_REQUIRED` bloquean. `TCP_LAB_EXPLICITLY_APPROVED` solo representa una autorización externa real de laboratorio TCP; no cifra ni autentica al servidor y no puede declararse para eludir un requisito TLS.
- Referencias HTTP, red/autenticación de servidor y credenciales/timeouts en `sigi4c.operational.http.authorization-reference`, `network-server-review-reference` y `credentials-timeouts-review-reference`, respectivamente bajo el mismo prefijo.
- `sigi4c.operational.http.valid-until`: instante ISO-8601 de fin de autorización. No debe superar la vigencia de ninguno de los permisos/revisiones.
- Límites revisados `sigi4c.operational.jdbc.connect-millis`, `outbound-millis`, `login-seconds` y `read-millis`, sin valores sugeridos aquí.
- Catálogo `app.auth.mock.aliases.<alias-aprobado>` con IDs existentes y aprobados en SIGI4C; sin valores H2 por defecto ni resolución por nombre histórico.
- `sigi4c.operational.http.registration-reference` ausente/vacío para lectura. Solo E puede suministrar una referencia de escritura independiente y distinta de las referencias de lectura/acreditación y HTTP.

`spring.main.web-application-type=none` sigue describiendo la fase 06G. El contexto HTTP posterior lo construye explícitamente el orquestador con un entorno distinto, sin credenciales o flags de preparación. El launcher no lee `.env` ni `application.properties`; no trasladar al proceso la configuración del datasource histórico.

La bandera HTTP o el argumento de arranque no constituyen una autorización administrativa. El código verifica coherencia/presencia de referencias, no su autenticidad criptográfica. Registrar el GO en el canal protegido antes de suministrarlas.

Una acreditación es puntual: no demuestra disponibilidad indefinida ni impide que cambien permisos/código después. 06H comprueba vigencia entre fases, bloquea peticiones vencidas y programa el cierre por caducidad. El propietario puede revocar mediante `RunningHost.revoke()`; no existe endpoint administrativo. No hay renovación ni fallback histórico automático.

La caducidad no interrumpe mágicamente un JDBC que ya esté bloqueado dentro de la preparación: se detecta al recuperar el control y se cierra la unidad sin abrir HTTP. Por ello la revisión de límites, cancelación y recuperación real del driver es obligatoria.

Al cerrar la ventana: detener consumidores, cerrar `ReadyServices` —fábrica privada antes de pools—, comprobar sesiones y bloquear cuentas cuando corresponda. No dejar pools abiertos para “ahorrar el siguiente login”.

En el host 06H usar `RunningHost.close()`/`revoke()` o `SIGTERM` dirigido a su JVM. Primero se cierra la puerta de peticiones, después HTTP —con cierre gradual acotado— y después la fábrica/pools de 06G. No matar el daemon Gradle como sustituto de esa secuencia. Comprobar sesiones residuales desde el canal DBA antes de finalizar el estado temporal de las cuentas.

## 6. Hito E cerrado: procedimiento, COMMIT y persistencia

La ejecución aprobada se documenta en la sección 12 del informe único. No queda pendiente una prueba de rollback, idempotencia o concurrencia en Oracle para cerrar este hito:

- Solicitud **21**, persona **11**, participación **8**, `REGISTRADA`, `ID_CASO NULL`.
- **Un único POST Angular 201**, procedimiento existente y COMMIT visible desde conexiones independientes.
- **Persistencia JDBC RO/REG después de un reinicio Spring Boot** acreditada.
- Comprobación HTTP adicional posterior: **pendiente de ejecución real**, corregida y ensayada solo offline.
- RO/REG restituidas, cero sesiones y evidencias originales inmutables, incluidos los estados globales de error.

No reenviar el POST, volver a invocar REGISTRAR_INTERNA, eliminar la fila, reseedear identity o reinstalar fixtures. La solicitud 21 no es un candidato disponible para otra creación.

## 7. Recuperación, cierre y exclusión de XEPDB1

- Definir responsables de cancelación, cierre de pools, inspección de sesiones y eventual intervención DBA autorizada. No reiniciar servicios, matar sesiones Oracle o desbloquear cuentas automáticamente.
- Registrar el estado final de cuentas/sesiones, filas sintéticas afectadas, resultados de lectura y excepciones sanitizadas; no guardar contraseñas, tokens o filas personales en logs de revisión.
- Contrastar la relación servicio/PDB y las sesiones desde un canal administrativo independiente: **XEPDB1 no es un origen de este runtime**.
- La política rechaza autorizar `xepdb1` incluso cambiando URL y servicio aprobado; la guarda rechaza una sesión conectada al histórico.
- Mantener una sola PDB operativa prevista, SIGI4C. No conectar el host habitual a XEPDB1 en paralelo “para comparar” ni copiar IDs entre orígenes.
- Las comprobaciones administrativas de línea base histórica, si se autorizan, deben ser independientes del runtime y no implican alta, carga o modificación del histórico.
- Conteos iguales no prueban integridad fila a fila; no presentar la evidencia incompleta de `PUBLIC` como una comparación histórica superada.

**Criterio de cierre:** evidencias revisadas, destino acreditado, permisos esperados, recursos cerrados y ninguna intervención no autorizada. Si falta una condición, no habilitar HTTP y mantener documentado el bloqueo.

## 8. Consulta real de fichas 21/3 — autorización recibida y ventana cerrada

El responsable autorizó expresamente una ventana de lectura de hasta 15 minutos (10 de recorrido y 5 de cierre), aceptando los riesgos de TCP local/credenciales temporales/auditoría. Referencia `USER_EXPLICIT_REQUEST_DETAIL_RO_21_3_20261204T093724Z`, inicio `2026-12-04T09:37:24.943569Z`, trabajo hasta `09:47:24.943569Z`, cierre máximo `09:52:24.943569Z`. No se reutilizó E ni se repitieron B/C/D/E.

| Comprobación | Resultado real |
|---|---|
| Host, identidad y permisos | Solo lectura, alias lab-docente-a/persona 11, sin referencia ni permiso de registro |
| Solicitud 21 | GET Angular 200; participación 8, REGISTRADA, certificado null; coincide con RO |
| Solicitud 3 | GET Angular 200; participación 13, EMITIDA, certificado 1/LAB4C-CERTIFICADO, emisión 2025-04-04 11:00 -05:00; coincide con RO |
| Navegación final/recarga/logout técnico | No completados; cierre tardío de un diálogo retiró la ficha reabierta |
| Negocio/PDF | Cero intentos; sin DML, procedimiento de escritura, generación o descarga |
| Cierre | `09:38:16.448672Z`: todos los procesos/pools cerrados, RO/REG LOCKED/NONE, cero sesiones, sin recuperación |

Las respuestas y comparaciones están acreditadas; **no se presenta la captura de la solicitud 3 como una ficha estable**: muestra la bandeja después de que desapareciera el diálogo. Se conservaron los resultados originales `success=false`. Evidencia `/tmp/opencode/sigi-detail-live-nuh1lt2_/`; no se reintentó bajo esa autorización. La nueva validación independiente posterior se detalla en la sección 10.

## 9. Incremento siguiente implementado offline: certificados emitidos

La bandeja reutiliza su GET con el nuevo parámetro opcional **`issuedOnly=true`**. Se aceptan solo `true`/`false` sin repeticiones; ausencia equivale a false. El filtro `estado='EMITIDA'` se aplica antes de paginar y en COUNT, respetando titularidad y vía interna. No genera certificados, concede permisos ni filtra solamente la página actual. El GET de detalle no admite ese parámetro.

La reapertura del diálogo queda bloqueada hasta `onHide`, evitando la limpieza tardía del overlay PrimeNG. La automatización respeta botones deshabilitados y distingue etapas.

**Validación offline:** 28 pruebas backend de consulta/validación y 19 Angular, más Brave con API doble: dos fichas consecutivas, cierre, recarga, «Mis certificados emitidos», apertura desde la vista filtrada y logout. Ningún Oracle o POST de negocio. La limitación ya observada del launcher Karma requirió SIGTERM después de 19/19; no se declara una salida nativa 0.

Esa versión se confirmó posteriormente bajo **otra autorización exclusivamente de lectura**, descrita en la sección 10. No se abrió una ventana automáticamente ni se reutilizó la anterior. No hace falta repetir B/C/D/E ni el reinicio de persistencia para aceptar E; no se autorizan aquí emisión, PDF real o cambios de grants.

## 10. Validación real satisfactoria — catálogo y corrección de diálogo

Autorización **`USER_EXPLICIT_ISSUED_DETAIL_RO_21_3_20261204T161903Z`**: inicio `2026-12-04T16:19:03.204488Z`, trabajo máximo hasta `16:29:03.204488Z`, cierre máximo `16:34:03.204488Z`. Provisión mínima RO/REG mediante el canal existente y sus guardas intactas; la etiqueta administrativa D solo selecciona el protocolo conjunto, no repite el hito D. Sin referencia de registro, escrituras, PDF, grants/perfiles o XEPDB1.

| Comprobación | Resultado |
|---|---|
| Permisos de lab-docente-a | Solo VIEW_OWN_CONTEXT/PARTICIPATIONS/INTERNAL_REQUESTS; no CREATE |
| Catálogo Angular | Solicitud 3 EMITIDA, certificado 1/LAB4C-CERTIFICADO, emisión 2025-04-04T11:00:00-05:00; 21 no aparece |
| Seguimiento Angular | Solicitud 21 REGISTRADA, participación 8 y certificado null; sigue accesible al volver a todas |
| Detalles HTTP | GET 200 desde Angular; DTO completos coinciden con lectura RO independiente |
| Filtro backend previo a paginación | Sin filtro, page=0/size=1 → 21, total=3/páginas=3; con issuedOnly=true → 3, total=1/páginas=1 |
| Página/filtros combinados | page=1/size=1 filtrada vacía con total=1; participación 8 filtrada → total=0; participación 13 → solicitud 3/total=1 |
| Navegación | Cierre e intento inmediato de reapertura bloqueado durante onHide; nueva apertura apenas habilitada estable; recarga y logout 204 correctos |
| Intentos de negocio/PDF | 0/0; interceptor bloqueaba mutaciones y rutas PDF |
| Cierre final | **16:19:40.344189Z**, RO/REG LOCKED/NONE, cero sesiones y cliente administrativo cerrado; sin recuperación ni incertidumbre |

`result.json`, `functional.json` y `browser-result.json` terminaron **success=true**. Evidencia sellada en `/tmp/opencode/sigi-issued-live-DtVOmuvx/`, con hashes, capturas y constancia de cierre. Los originales de intentos previos y E conservan sus estados reales. No se continuó consultando Oracle: toda la preparación PDF posterior fue offline.

## 11. Verificación PDF técnica, sin Oracle

Estado histórico de esta etapa: todavía no existía un endpoint de documento. Las secciones 12 y 14 describen el ensayo técnico posterior; sigue sin existir una descarga institucional V2. El CRUD `template-demo` no se utiliza para emitir.

Para repetir únicamente las pruebas nuevas, desde `backend/`:

```bash
bash ./gradlew --offline --no-daemon test --tests '*CertificatePreviewRendererTest' --console=plain
```

Para producir **solo el ensayo sintético**, sin Spring/Oracle/API:

```bash
umask 077
output=$(mktemp -d /tmp/opencode/sigi-pdf-preview-XXXXXXXX)
bash ./gradlew --offline --no-daemon -q certificatePreviewFixture > "$output/preview.html"
/home/erick/.nvm/versions/node/v24.14.1/bin/node src/test/scripts/certificate_preview_browser.mjs --synthetic-only "$output/preview.html"
```

El script requiere Brave, `pdfinfo` y `pdftotext` instalados; no instala dependencias. Rechaza entrada sin la etiqueta sintética y la marca técnica, bloquea peticiones del documento y comprueba cero peticiones, visualización HTML, PDF válido A4/una página, textos/offsets y marca sin firma. Cierra su navegador; no levanta servidores. El archivo `synthetic-preview.pdf` es **un artefacto de prueba sin validez institucional**, no un certificado emitido por el sistema.

Resultado: **21 pruebas nuevas y smoke PDF satisfactorios**, evidencia `/tmp/opencode/sigi-pdf-preview-pr2t31bd/`. No se añadieron bibliotecas ni rutas, ni se generó el PDF de LAB4C-CERTIFICADO.

Antes de un PDF institucional faltan contenido/plantilla y un contrato autorizado para el firmante histórico y sus datos, límites/validación de imagen y permisos de descarga. La regeneración no puede usar el firmante activo actual ni suponer que los datos actuales de persona/actividad equivalen a los de emisión. V2 conserva la referencia de firma, pero no una instantánea de todo el contenido. Esas decisiones no se inventan ni se verifican con una nueva consulta implícita.

## 12. Flujo técnico Spring Boot → Angular → PDF — exclusivamente sintético

**Completado offline.** OpenHTMLtoPDF 1.2.4 (LGPL 2.1+) y sus dependencias, incluido PDFBox 3.0.8, se incorporaron tras aprobación expresa. Las pruebas funcionan ahora con Gradle `--offline`; la primera resolución autorizada consultó Maven Central, no Oracle. No se utiliza Brave/CDP en el generador Java.

### Contrato HTTP de laboratorio

`GET /api/v1.0/private/me/certificate-requests/{requestId}/technical-preview.pdf`

- Solo el host H2 de pruebas ensambla el servicio, con el modo explícito `--synthetic-pdf` y perfiles `mock,synthetic-pdf`. Los hosts Oracle/normales no lo ensamblan; `template-demo` no se activa.
- Exige la sesión y `VIEW_OWN_INTERNAL_REQUESTS`; `InternalRequestQueryService.detail` resuelve propietario y vía interna. No acepta nombres, persona, firma, plantilla o contenido desde parámetros. Todos los query params se rechazan.
- **200**: application/pdf; attachment con `vista-previa-tecnica-solicitud-{ID-numérico}.pdf`; Content-Length exacto, Cache-Control `no-store, private, max-age=0`, Pragma no-cache, Expires 0, nosniff y modo `synthetic-technical-preview`.
- **400**: ID inválido, parámetros adicionales o solicitud propia no EMITIDA/sin certificado. **401**: sin sesión. **403**: sin capacidad. **404**: ajena/externa/inexistente sin distinguirlas. **503**: generación fallida/límite, sin detalles del motor.
- Salida en memoria de hasta **1 MiB**, PDF parseable A4/una página y marca visible obligatoria. El parser XML prohíbe DTD/entidades externas; lista cerrada de elementos y políticas del motor bloquean recursos externos. La CSP HTML por sí sola no sería suficiente.
- Usa la fuente LiberationSans incluida en PDFBox por stream de classpath, sin descargar ni copiar fuentes del sistema. No crea imágenes de firmas, logos, QR o texto certificante.

### Ejecución funcional acotada

Desde la raíz, con las dependencias ya disponibles:

```bash
/home/erick/.nvm/versions/node/v24.14.1/bin/node frontend/scripts/technical-pdf-browser-check.mjs
```

El runner levanta el **host H2 existente** mediante la tarea `syntheticPdfDemo`, Angular `synthetic-pdf` en 14206 y Brave solo como consumidor. Rechaza puertos ocupados. No inicia Docker, cuentas o conexiones Oracle. Descarga una sola vista técnica mediante el botón Angular, compara el archivo guardado con la respuesta Spring y verifica A4, metadatos/offsets, marca, solicitud registrada sin acción y logout. Intercepta mutaciones de negocio y cierra todos los procesos/JPA/H2.

También pueden iniciarse manualmente, desde sus respectivas carpetas:

```bash
# backend/
bash ./gradlew --offline --no-daemon syntheticPdfDemo
# frontend/, usando el Node absoluto disponible en este laboratorio
/home/erick/.nvm/versions/node/v24.14.1/bin/node node_modules/@angular/cli/bin/ng.js serve --configuration=synthetic-pdf
```

Pruebas focalizadas de backend (sin suites generales):

```bash
bash ./gradlew --offline --no-daemon test --tests '*CertificatePreviewRendererTest' --tests '*CertificatePdfGeneratorTest' --tests '*CertificateTechnicalPdfServiceTest' --tests '*CertificateTechnicalPdfHttpTest' --console=plain
```

Resultado acreditado: **48 casos backend distintos** (45 en la ejecución principal y 3 adicionales), **30 Angular** (19 del detalle y 11 del Blob), y recorrido final completo en `/tmp/opencode/sigi-technical-pdf-flow-0GhknU/`. PDF descargado **14.097 bytes**, SHA-256 `efe6689f43ad90b0f2625b9c3618c0ecfb1bc6e60b2dd6fb9df2a70722f05d2f`, igual a Spring. El backend cierra por SIGTERM solicitado; Gradle informa JavaExec 143 tras completar hooks de Tomcat/JPA/H2, no se presenta como una salida nativa 0 del launcher. Las pruebas unitarias backend sí finalizaron nativamente con éxito. Karma informó 30/30 y requirió cierre asistido.

**Limitación de la ejecución única solicitada:** no se logró una sola invocación total del runner. Hubo un arranque detenido por un argumento CLI no admitido, un intento que obtuvo el PDF HTTP 200 pero no descargó y otro detenido al configurar el contexto Brave, antes del login. Se diagnosticó el contexto privado con Brave aislado, sin Spring/Angular/Oracle, y el recorrido final sí completó una descarga. Los `success=false` se conservan; no se confunden con el resultado final. No se repitieron baterías ni escenarios Oracle.

El modo CLI `--incognito` de este Brave no permite localizar su contexto mediante la API de descargas. El runner final crea un contexto privado explícito mediante CDP y observa sus eventos en el canal del navegador. No se cambiaron Angular ni el motor para encubrirlo. Véanse evidencia y decisiones institucionales en la sección 18 del informe existente.

**No habilitar este endpoint en Oracle como atajo.** El siguiente paso único es aprobar institucionalmente contenido/plantilla versionados y contrato de lectura histórica. Si esa aprobación requiere evidencia Oracle, la propuesta mínima condicionada de la sección 18 es solo lectura y requiere autorización nueva; no está ejecutada ni autorizada por este procedimiento.

## 13. Contrato de lectura histórica — preparación offline, no nueva fase Oracle

La sección 19 del informe existente concreta procedencia, requisitos realmente documentados, campos por categoría, opciones de fidelidad y seis decisiones para el tutor. No se encontró una aprobación institucional de texto/plantilla/logos en el repositorio revisado. Ni el fixture ni el estado EMITIDA suplen esa aprobación.

Se implementó únicamente un ensamblador de **hechos en memoria**, no un lector JDBC/JPA ni un documento institucional completo:

- Entrada interna con referencias explícitas CERTIFICADO.ID_SOLICITUD / ID_DIRECTOR_FIRMANTE y titular/vía de la solicitud; no es un payload aceptable desde Angular.
- Reutiliza DTO/mapper de seguimiento, detalle de participación y las dos capacidades actuales de consulta. Esas capacidades no equivalen a una autorización institucional de firma/PDF.
- Conserva al firmante exactamente referenciado, ACTIVO o INACTIVO, sin buscar al director actual. No incluye BLOB o imagen de prueba.
- Comprueba proyecto directo XOR actividad y el tipo de detalle de libro/publicación/grupo/red. No requiere proyecto asociado, ISBN/DOI o fechas opcionales ausentes para poder leer hechos.
- Ausencia de un campo estructural, vínculo contradictorio o colección no leída se rechaza; una colección leída y vacía no se rellena. Un recurso ajeno/externo/ausente mantiene el mismo not-found.
- Resultado explícitamente incompleto para uso institucional: datos actuales y referencia de firmante, sin snapshot, vínculo histórico de plantilla ni firma autorizada. No hay integración nueva con el PDF ni un componente ficticio que declare esas dependencias satisfechas.

Única clase de pruebas ejecutada en la versión final, desde `backend/`:

```bash
bash ./gradlew --offline --no-daemon test --tests '*CertificateHistoricalReadAssemblerTest' --console=plain
```

**40 casos nuevos aprobados**, Gradle nativo 0; sin contexto Spring, BD/H2, SQL/DML, Docker, Oracle, BLOB, servidor, navegador o PDF. No se repitieron las 48/30 pruebas del incremento anterior. Evidencia `/tmp/opencode/sigi-historical-read-final-3q6bqsxt/`. Se conserva además la primera ejecución de 39 casos anterior a añadir la comprobación de hora de Oracle DATE.

**No hace falta Oracle para resolver las decisiones de contenido/fidelidad.** Solo si después resulta indispensable contrastar referencias físicas, la única operación propuesta en la sección 19 sería una lectura administrativa acotada de solicitud 3/certificado 1/persona 11 en SIGI4C, sin extraer BLOB, nombres/identificaciones o abrir RO/REG. Requiere autorizar expresamente destino, cuenta/canal, campos y cierre en otra ventana. No amplía grants ni autoriza esta tarea a iniciarla.

## 14. Demo manual unificada H2 — sin Oracle

Este apartado es la guía vigente para la revisión personal. **No ejecutar un supervisor o runner que cierre automáticamente la sesión manual.** Los servicios que ya estaban abiertos no se detuvieron ni se reiniciaron durante la implementación.

### Arranque y restablecimiento controlado

El backend iniciado antes de este cambio **no incorpora el código nuevo**. Cuando hayas terminado de consultar esa sesión, ciérralo desde su terminal propia y espera el cierre de Tomcat/JPA/H2. **Reiniciarlo descarta solicitudes/certificados añadidos a esa H2**, reconstruyéndola desde el fixture; no afecta Oracle. No usar `kill` por puerto ni cerrar procesos ajenos.

Terminal backend, desde `backend/`:

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
export PATH="$JAVA_HOME/bin:$PATH"
bash ./gradlew --offline --no-daemon syntheticPdfDemo
```

Terminal frontend, desde `frontend/` (si ya sirve esta configuración y compiló los cambios, puede seguir abierto):

```bash
/home/erick/.nvm/versions/node/v24.14.1/bin/node node_modules/@angular/cli/bin/ng.js serve --configuration=synthetic-pdf
```

URL **http://127.0.0.1:14206/#/login**, Spring **127.0.0.1:18086**. No usar `sigi4c-oracle`, puertos 14207/18087, Docker ni archivos `.env`. Estos son los launchers existentes, compilados con los cambios; no se arrancó otra instancia en sus puertos ocupados. El ensamblaje nuevo se verificó por HTTP en un puerto efímero y una H2 propia.

### Recorrido visible que debe realizar el usuario

1. Ingresar con **Docente Uno — H2 sintético**, alias `docente-carlos`, sin contraseña.
2. En el portafolio cambiar claro→oscuro y oscuro→claro. Revisar «Todas las categorías» y «Todos los estados», cerrados, enfocados, abiertos y con una opción seleccionada. Fondo, borde y aro cambian sin interpolación; el foco permanece visible. Un distintivo discreto identifica el modo demostración.
3. Encontrar **participación 8104**, **Libro integral sin proyecto**, función **Autora**. El número ahora aparece en la tabla y en el detalle para distinguir participaciones de la misma actividad.
4. Abrir detalle: inicialmente no hay solicitud para 8104. Pulsar «Solicitar certificado», revisar el aviso de simulación y confirmar una sola vez. Backend registra/evalúa en su transacción: devuelve **EMITIDA**, número/fechas e identificador **SYNTHETIC-LAB-{número de solicitud}**. No fijar esos IDs desde Angular ni confundirlos con el certificado preexistente `SYNTHETIC-6A-CERT`.
5. Pulsar **«Descargar PDF»** desde ese seguimiento o desde «Mis certificados emitidos» → «Ver detalle». La propuesta vigente `research-demo-v4` usa ambos logos existentes y el fondo `fondos-certficados-espe.jpeg`, encabezado ESPE/UGI, título CERTIFICADO y texto por categoría. Comprobar destinatario **Docente Uno**, libro **Libro integral sin proyecto**, función **Autora**, período no registrado, fecha/identificador backend, **«Sangolquí, {fecha de emisión}» en una sola línea**, firma vacía y pie **VISTA PREVIA · DEMOSTRACIÓN · SIN VALIDEZ INSTITUCIONAL**. El uso de imágenes, UGI y lugar se limita a esta propuesta académica. El PDF lo genera Spring; no se guarda en Oracle. Los nombres/descripciones sintéticos almacenados se conservan.
6. Cerrar/reabrir el detalle, recargar el navegador y consultar otra vez: mismo número y certificado, sin alta nueva. Salir y volver a ingresar conserva los datos mientras siga viva esa H2. La bandeja de solicitudes y el catálogo emitido reutilizan el mismo seguimiento.
7. Escenario negativo: **participación 8105**, **Proyecto integral**. Confirmar el registro; permanece **REGISTRADA**, aparece en solicitudes, no en emitidos y no ofrece PDF. Su seguimiento se conserva; no representa una denegación institucional ni depende de liquidación/antigüedad.

**Fallo y reintento:** un fallo durante la emisión simulada revierte tanto el alta de solicitud como el certificado; no deja una solicitud huérfana. Un timeout de red puede ocultar un resultado ya confirmado: reconsultar o reintentar la misma participación es seguro. Una descarga fallida no elimina solicitud/certificado; se reintenta solo el GET. No hay botones para provocar fallos ni un endpoint de emisión paralelo.

**Cierre personal:** salir de la UI y Ctrl+C en las terminales propias. Si JavaExec deja el host vivo, identificar exclusivamente el PID de tu `Sigi4cDemoHost` y enviar SIGTERM a ese PID, esperando cierre JPA/H2. El 143 de JavaExec por parada solicitada no es un fallo funcional. No repetir pruebas Oracle ni registrar otra vez el par histórico 11/8.

### Pruebas nuevas ejecutadas

Desde `backend/`, con Java 17:

```bash
bash ./gradlew --offline --no-daemon test --tests '*Sigi4cSyntheticIssuanceTest' --tests '*Sigi4cFullSyntheticDemoHttpTest' --tests '*CertificateDemoLayoutTest' --console=plain
```

**20/20**, salida nativa 0. Compilación Angular `synthetic-pdf` correcta. Ocho casos nuevos de interfaz satisfactorios, aunque Karma requirió SIGTERM del proceso de pruebas; no se presenta como salida limpia. Ocho casos de tema antes/después, cero POST de negocio. Evidencias y archivos en la sección 20 del informe existente. No se ejecutó un recorrido automatizado de alta en tu sesión: la demostración manual anterior queda para ti.

**Actualización visual posterior (sección 21):** 48 verificaciones backend focalizadas aprobadas y 76 aserciones Angular satisfactorias, sin suites generales. Karma siguió necesitando cierre asistido; los 30 casos de diálogos se revalidaron sin NG0205 después de ordenar su cierre en las pruebas. Las 24 combinaciones de borde/foco pasaron sin escrituras de negocio. La emisión automática sigue usando **condiciones provisionales de laboratorio**, sin cambio alguno; el distintivo discreto no convierte el entorno en producción. El nuevo PDF del backend requiere un reinicio decidido por el usuario cuando acepte restablecer H2, nunca automático.

**Refinamiento v4 (sección 22):** 48 pruebas backend de composición/recursos/seguridad/HTTP y 11 aserciones Angular de descarga, sin suites generales. La fecha procede de `issuedAt`, no del reloj al descargar; probado además con 29 de febrero de 2024. Imágenes empaquetadas desde sus fuentes existentes, sin servidor Angular ni rutas absolutas de ejecución. Para ver v4, reiniciar **solo cuando el usuario lo decida** el backend con el comando ya indicado; esto restablece H2. No hace falta cambiar/reiniciar Angular. No cerrar servicios ni arrancar Oracle automáticamente.
