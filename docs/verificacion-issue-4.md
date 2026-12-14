# Verificación del Issue #4

Ejecución del 13 de diciembre de 2026 en Windows 11, JDK Temurin 21.0.9, Maven Wrapper del repositorio, Spring Boot 4.0.10, Docker y PostgreSQL 16.16 con READ COMMITTED. La [matriz de requisitos](movimientos-contabilidad.md) explica el alcance de la integración. Los datos de prueba son sintéticos.

## Ejecución reproducible

Desde la raíz del repositorio, con JAVA_HOME apuntando al JDK 21, ejecutar en PowerShell los siguientes comandos. En Linux se usa `./mvnw`.

```powershell
.\mvnw.cmd -B -ntp clean verify "-Dtest=*Test,!CajaahorroApplicationTests"
.\mvnw.cmd -B -ntp test "-Dtest=*IT" -Dmedir=true "-Djacoco.destFile=target/it.exec"
```

La primera orden compila, empaqueta y genera la cobertura unitaria en `target/site/jacoco/index.html`. La segunda requiere Docker, crea una base descartable con Testcontainers y escribe los ejemplos y CSV de tiempos bajo `target/evidencia`. No requiere cargar datos en la BD local. Se debe incluir `-Dmedir=true` para las dos mediciones opcionales. Las pruebas *IT se seleccionan explícitamente.

Para repetir también el test de arranque original, usar un datasource preparado como indica el README o apuntar `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` y `SPRING_DATASOURCE_PASSWORD` a una base aislada. La segunda orden utilizada en la ejecución registrada fue la siguiente.

```powershell
.\mvnw.cmd -B -ntp test "-Dtest=CajaahorroApplicationTests,*IT" -Dmedir=true "-Djacoco.destFile=target/it.exec"
```

| Ejecución | Casos | Fallos | Errores | Omitidos |
|---|---:|---:|---:|---:|
| Base f03bc51, test original antes de editar | 1 | 0 | 0 | 0 |
| Unitarias finales, incluidos controles de controlador con MockMvc | 52 | 0 | 0 | 0 |
| Integración HTTP y PostgreSQL | 22 | 0 | 0 | 0 |
| Test original conservado en la ejecución final | 1 | 0 | 0 | 0 |
| **Total final sin contar dos veces la base** | **75** | **0** | **0** | **0** |

La ejecución de integración se divide en ConsultaSaldoIT (1), ContabilidadIT (1), LibroDiarioIT (4) y MovimientoIT (16). Varios casos agrupan más de una operación HTTP. El test base se ejecutó con una base PostgreSQL independiente del contenedor de los IT. El código de producción carece de datos precargados y de adaptadores que concedan permisos por defecto.

## Resultados que se deben poder repetir

| Caso | Preparación y acción | Resultado esperado y observado |
|---|---|---|
| RF-008, figura 4 | Saldo 500,00. Resumir y luego confirmar un depósito de 100,00. | Resumen sin persistir. Confirmación con saldo 600,00, una cabecera, dos líneas, un movimiento, dos eventos y comprobante número 1 en la base nueva. |
| RF-009, saldo y límite | Dos retiros de 200,00 ante tope 300,00. Luego, en otro caso, dos de 275,00 con saldo 500,00 y tope 1000,00. | Cada par obtuvo HTTP 200 y 409. Saldo final 300,00 y 225,00 respectivamente. Quedó un único asiento en cada caso. |
| Cierre frente a actualización | Bloquear una cuenta con saldo cero, actualizar a 25,00 y solicitar cierre mientras la escritura está pendiente. | Se observó la espera en pg_stat_activity. Tras confirmar, la cuenta siguió activa con 25,00. |
| RF-010/011 | Mínimo 10,00 y tipo fijo 50,00. Intentar retirar 10,01 del tipo libre con solo 10,00 de ese tipo y 50,00 restringidos. | Se impidió usar saldo del tipo restringido. Liquidación habilitada únicamente por el adaptador de prueba. Garantías vigentes, vencidas y pignoración bloquearon el retiro. |
| RF-012 y SEG-05 | Once solicitudes en menos de un minuto. Identidad ausente, permiso insuficiente, cuenta ajena, formato e historiales con empate. | Se verificaron 401/403/404/400, 200 con hasta tres registros y 429. JSON sin otros campos financieros o identificadores en errores. |
| RF-018, CON-01 | Interrumpir la inserción del movimiento y, en otro caso, cortar la conexión de prueba al auditarlo. | HTTP 500 genérico. Una consulta posterior desde otra transacción comprobó saldo 500,00 y cero movimientos, cabeceras, líneas y eventos. El depósito siguiente llegó a 600,00. Las trazas del fallo inyectado son esperadas en el servidor. |
| RF-019, CON-02 | Dos reversos simultáneos. Cerrar una jornada cuadrada, repetir, intentar contabilizar de nuevo y provocar un descuadre de 0,01 en otra fecha. | Un reverso HTTP 201 y un 409, original intacto y lados invertidos. Un solo cierre, con rechazo del duplicado, del asiento tardío y del cierre descuadrado. |
| DAT-03, RD-05 | Intentar UPDATE y DELETE como operador no propietario en AsientoContable, DetalleAsiento, Movimiento y BitacoraAuditoria. | PostgreSQL rechazó las ocho operaciones con SQLSTATE 42501. También se verificó con psql ausencia de TRUNCATE. |
| RF-020, USA-05, INT-03 | Incluir ambos extremos del intervalo y excluir la primera fila del mes siguiente. Reabrir los archivos generados. | Cuatro líneas cronológicas y totales Debe = Haber = 17,55 en los tres formatos. Se verificaron los filtros, la precisión y el permiso adicional de exportación. |
| Entrada y OpenAPI | Probar confirmar numérico y de texto, id fraccionario e inspeccionar esquemas de respuestas. | El primer ensayo aceptó el entero 1 como true. Se acotó la conversión JSON a los DTO financieros. Las pruebas finales exigieron 400 y verificaron los esquemas de éxito y de error. |

## Cobertura unitaria de Ingresos y Egresos · RNF-MAN-02

JaCoCo 0.8.14 registró **111 de 140 líneas (79,29 %)**, 72 de 80 ramas (90,00 %) y 697 de 904 instrucciones (77,10 %). Para evitar incorporar las pruebas de integración se tomó el informe inmediatamente después de la primera orden. Incluye el repositorio aunque su SQL solo se ejercita con PostgreSQL. El umbral del 70 % se supera en este alcance de M5. Crédito corresponde a otro módulo.

Para reproducir el cálculo, en el CSV de JaCoCo se suman LINE_COVERED y LINE_MISSED de las clases siguientes. El denominador es la suma de ambas columnas. La selección incluye la auditoría compartida y el conversor de identificadores contables. Excluye otros módulos, el manejo común de errores y la autenticación transversal.

```powershell
$clases = 'ContabilidadController','AsientoRepository','AsientoRepository.Cuadre',
    'AsientoContable','DetalleAsiento','TipoAsiento','AsientoRequest','AsientoResponse',
    'CierreDiarioRequest','CierreDiarioResponse','LineaContable','ServicioContable',
    'EnteroFinanciero','AuditoriaFinanciera','AuditoriaRepository'
$filas = Import-Csv target/site/jacoco/jacoco.csv | Where-Object { $_.CLASS -in $clases }
$cubiertas = ($filas | Measure-Object LINE_COVERED -Sum).Sum
$omitidas = ($filas | Measure-Object LINE_MISSED -Sum).Sum
[math]::Round(100 * $cubiertas / ($cubiertas + $omitidas), 2)
```

## Rendimiento y despliegue

| Requisito | Medición local | Alcance pendiente |
|---|---|---|
| REN-01 | Se verificó funcionalmente la consulta, incluido su índice por cuenta, fecha e id. | Falta la prueba de 50 usuarios durante 10 minutos con identidades válidas, límite de frecuencia y P95 de 2 s. |
| REN-02 | 100 depósitos y 100 retiros por HTTP, uno a la vez. Máximos 64 y 37 ms. Medias 29,83 y 25,04 ms. | Repetir con autenticación, catálogo reales y carga representativa antes de certificar el umbral de 3 s. |
| REN-04 | Diario mensual de 5.000 asientos y 10.000 líneas. JSON 268 ms, PDF 1.018 ms y XLSX 4.068 ms. Totales de 228.350,00 por lado en JSON. | Una medición por formato en este equipo. Faltan las condiciones representativas y los otros tres reportes del equipo. |
| REN-05 | Veinte solicitudes concurrentes a cuentas distintas produjeron veinte asientos y veinte comprobantes únicos. | Se usó una identidad de prueba. Faltan veinte sesiones distintas y pruebas integradas con créditos. |

El JAR se arrancó en la interfaz local `https://127.0.0.1:18084` con certificado temporal y sin dobles de prueba. Se negociaron TLS 1.2 y 1.3. El tráfico HTTP plano al mismo puerto recibió 400. `/v3/api-docs`, `/swagger-ui.html` tras redirección y el paquete JavaScript de Swagger devolvieron 200. Se compararon las nueve rutas previas con las diecinueve finales y se conservaron sus operaciones. Cuatro solicitudes representativas sin credencial recibieron 401. Los servicios temporales se detuvieron después de la verificación.

## Límites transversales

- AD-01/02/03/05/07, DAT-01/02, RD-01/03 y CON-01/02 se verificaron en los casos de este módulo. Los importes se recogen a dos decimales sin redondear entradas inválidas. El cálculo de intereses y cuotas con HALF_UP corresponde a crédito.
- AD-04/06/08, SEG-01/02/03/04/05/06, INT-04 y RD-04/07 requieren completar identidad, RBAC, inactividad, despliegue TLS y controles de protección de datos. La prueba de permisos sobre bitácora no acredita retención de cinco años ni cumplimiento legal.
- MAN-01 y RD-06 requieren integración del catálogo y parámetros reales. La prueba sustituyó el código del parámetro y las cuentas de los dos lados, y leyó vigencias, importes y tipos reales del DDL en la base de ensayo.
- USA-01/02/03/04/06, INT-01/02 y RD-02 incluyen criterios de interfaz, capacitación, navegadores y periféricos. Se probaron el resumen y mensajes del backend. Quedan las comprobaciones con usuarios y la interfaz. DIS-01/02 y POR-01 requieren medición operativa, restauración de respaldos y despliegue cruzado.

La contribución se desarrolló con asistencia de Codex. El material de la asignatura, las conversaciones y la revisión individual para el anexo se conservan fuera del repositorio.
