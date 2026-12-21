# Movimientos y contabilidad · Grupo 06

**Josué Gabriel Sáenz Arias · [Issue #4](https://github.com/cris-nau/cajas-ahorro-grupo06/issues/4) · T02.03**

La [SRS, §§3–4 y anexo C](T02_01_Grupo06_Naula_Christian.pdf) fija los criterios. La [SDD, §§2–7 y figuras 4–5](T02_02_Grupo06_NaulaChristian.pdf) fija las capas y el orden de persistencia. La rama parte de `f03bc51` con RF-005/006 de Christian. La SRS amplía el resumen del issue con ingresos, egresos, cierre y exportación. Los tres formatos del diario y de los comprobantes forman parte de esta entrega.

**Estado de integración.** Las diez rutas nuevas están protegidas y conectadas con la seguridad del equipo:
- Desde el PR #12, `SeguridadFinancieraJwt` toma la identidad y los permisos del JWT (RF-002), y `ConfiguracionMovimientoPlanCuentas` toma las cuentas del plan de cuentas (RF-003, RF-007).
- La consulta de saldo (RF-012) usa la credencial del socio que emite ventanilla con `POST /api/socios/{id}/credencial-consulta`.

Ver [`seguridad.md`](seguridad.md). En las pruebas de integración, las identidades y los mapeos siguen viniendo de simulaciones. El [registro de verificación](verificacion-issue-4.md) describe el estado anterior a esa integración.

## Trazabilidad y aceptación

Las rutas llevan el prefijo `/api`. Cada fila muestra el resultado obtenido en el entorno de prueba y la dependencia pendiente.

| RF | Entrada o contrato | Criterio y resultado observado | Estado y prueba |
|---|---|---|---|
| 008 | POST `/movimientos/ahorros/depositos` · ServicioMovimiento | El resumen dejó 500,00 intactos. Al confirmar 100,00 se registraron 600,00, comprobante, asiento y auditoría. Dos fallos inyectados revirtieron todo. | Parcial · MovimientoIT. Faltan identidad y mapeo reales. |
| 009 | POST `/movimientos/ahorros/retiros` | Se respetaron el disponible, el tope acumulado y la última vigencia. En cada par concurrente incompatible se registró un retiro y se rechazó el otro. | Parcial · MovimientoIT. Falta el código y alcance definitivo del parámetro. |
| 010 | POST `/movimientos/aportaciones/depositos` | Se rechazaron socio y tipo inactivos, mínimo incumplido, importe fijo incorrecto y período inválido. Se guardó el período de los aportes válidos. | Parcial · MovimientoIT. Falta integración con RF-003/007 y comprobar RF-021 con Kevin. |
| 011 | POST `/movimientos/aportaciones/retiros` | Se bloquearon garantía vigente o vencida, pignoración, saldo insuficiente y tipo restringido. Se comprobó la liquidación con un proveedor de prueba. | Parcial · MovimientoIT. Faltan reglamento y contratos de garantías y liquidación. |
| 012 | POST `/consulta/saldo` · ServicioWebConsulta | Con 0, 1, 2 y 5 movimientos devolvió 0, 1, 2 y 3. Se comprobaron 401, 403, 404 y la petición 11 con 429. | Cumplido · ConsultaSaldoIT, ServicioWebConsultaTest, LimiteConsultasSaldoTest y CanalSocioSeguridadTest. La credencial del socio la emite ventanilla. |
| 018 | `ServicioContable.automatico` · interno | Requiere transacción activa. Partida doble exacta, veinte números distintos bajo concurrencia, ausencia de mapeo y fallos sin escrituras parciales. | Implementado y verificado en movimientos · ServicioContableTest y MovimientoIT. RF-016/017 aún no integrados. |
| 019 | POST `/contabilidad/asientos`, `/contabilidad/asientos/{id}/reverso`, `/contabilidad/cierre-diario` | Ingreso o egreso por líneas, dos reversos concurrentes con un solo éxito, original intacto, cierre único y rechazo por un centavo de descuadre. | Parcial · ContabilidadIT, ContabilidadControllerTest y MovimientoIT. Reverso directo limitado a administrativos. |
| 020 | GET `/reportes/libro-diario` · LibroDiarioService | Fechas inclusivas, filtros por cuenta y operación. Debe y Haber de 17,55 cada uno en JSON, PDF y XLSX reabiertos. | Implementado y verificado con permisos de prueba · LibroDiarioIT, LibroDiarioServiceTest y TablaExportableTest. Falta RBAC real. |

## Contrato HTTP

El operador de ventanilla envía la misma solicitud primero con `confirmar=false` y después con `true`. El resumen proyecta el saldo, identifica socio, cuenta, operación y monto y deja fecha, comprobante y asiento en blanco. No reserva fondos. La confirmación comprueba otra vez las condiciones y además valida la jornada y el plan contable. El modal corresponde a la interfaz. Una confirmación repetida es otra operación, por lo que el cliente debe evitar reintentos automáticos tras una respuesta incierta.

Ejemplos sintéticos para Swagger y los casos de `MovimientoIT`. Se usa el mismo cuerpo de ahorro para un retiro con su respaldo en `concepto`. En aportaciones el período AAAA-MM es obligatorio al depositar. Al retirar se exige el motivo en `concepto`.

```http
POST /api/movimientos/ahorros/depositos
Content-Type: application/json

{"numeroCuenta":"AHO-2026-000001","monto":100.00,"concepto":"Ventanilla","confirmar":false}
```

```http
POST /api/movimientos/aportaciones/depositos
Content-Type: application/json

{"numeroCuenta":"APO-1","monto":10.00,"idTipoAportacion":1,"periodo":"2026-11","concepto":"Prueba","confirmar":true}
```

```http
POST /api/consulta/saldo
Content-Type: application/json

{"cedula":"0100000009","numeroCuenta":"AHO-2026-000001"}
```

RF-012 usa POST de solo lectura para mantener cédula y cuenta fuera de la URL. La consulta SQL filtra por identificador autenticado del socio, cédula y cuenta en una sola instantánea. Ordena por fecha y después identificador descendentes. El límite por IP remota incluye intentos fallidos, usa una ventana móvil de 60 segundos por instancia y omite cabeceras de identidad aportadas por el cliente. En despliegues con proxy o varias réplicas hay que coordinar el límite en el punto de entrada. Las respuestas del canal no se almacenan en caché.

```http
POST /api/contabilidad/asientos
Content-Type: application/json

{"fecha":"2026-11-30","glosa":"Ingreso de prueba","referencia":"IT-19","lineas":[{"idCuentaContable":1,"debe":100.05,"haber":0},{"idCuentaContable":2,"debe":0,"haber":100.05}]}
```

```http
POST /api/contabilidad/asientos/1/reverso

POST /api/contabilidad/cierre-diario
Content-Type: application/json

{"fecha":"2026-11-30"}
```

```http
GET /api/movimientos/comprobantes/1?formato=PDF
GET /api/movimientos/comprobantes/1?formato=XLSX
GET /api/reportes/libro-diario?desde=2026-12-01&hasta=2026-12-31
GET /api/reportes/libro-diario?desde=2026-12-01&hasta=2026-12-31&idCuentaContable=1&tipo=DEPOSITO&formato=XLSX
```

El diario acepta `JSON` por defecto, `PDF` o `XLSX`. El tipo admite `DEPOSITO`, `RETIRO`, `ADMINISTRATIVO`, `REVERSO` y `AUTOMATICO` (incluye depósitos y retiros). Una cuenta contable filtra líneas, así que los dos totales de ese subconjunto pueden diferir. Los tres formatos usan la misma consulta y suman solo lo mostrado. PDF usa letras latinas y representa símbolos sin glifo mediante su código Unicode. Excel conserva como texto exacto los valores que superan quince dígitos significativos.

## Acuerdos de integración pendientes

### Edwin · [Issue #3](https://github.com/cris-nau/cajas-ahorro-grupo06/issues/3)

> **Resuelto.** `SeguridadFinanciera` y `ConfiguracionMovimiento` se implementaron en el PR #12, y la credencial del socio para RF-012 en el PR siguiente. Los acuerdos de abajo se conservan como referencia del contrato.

- `SeguridadFinanciera.actual()` debe resolver la identidad autenticada en el filtro común de RF-002, comprobar vigencia y entregar permisos de `AccionFinanciera`. Se exige id de usuario interno o, para consulta, id y cédula del titular autenticado. El proveedor ausente o la credencial inválida dan 401. La falta de permiso o la cédula ajena dan 403. La combinación de cuenta y titular inexistente da 404 genérico. Sin permiso de exportación no se descarga el diario.
- `ConfiguracionMovimiento.cuentas(tipoCuenta, operacion, cuentaContableAportacion)` resuelve Debe y Haber desde el catálogo real, incluida la contrapartida. La cuenta del tipo de aporte debe aparecer en el par. `codigoLimiteDiario()` identifica el parámetro acordado. La lectura se hace en cada retiro y descarta vigencias futuras. Sin configuración válida se responde 409. No hay códigos, importes ni usuarios predeterminados.
- `ReglasMovimientoRepository` lee tipos y parámetros del DDL sin duplicar entidades. Confirmar las lecturas con los servicios de RF-004/007 y conservar el bloqueo del tipo. El mínimo sirve de valor exacto si `es_monto_fijo`. Se exige tipo activo en depósitos. La política de retiros de tipos desactivados necesita revisión.
- Acordar el servicio único de bitácora. `AuditoriaFinanciera.registrar` exige la transacción del llamador. Guarda el operador y los saldos previo y nuevo vinculados al movimiento. Los nuevos asientos y cierres no tienen valor previo.

### Kevin · [Issue #6](https://github.com/cris-nau/cajas-ahorro-grupo06/issues/6)

Servicio interno para usar desde el caso de desembolso o pago autorizado, con una transacción Spring activa. La llamada siguiente presupone líneas y cuentas ya resueltas por el módulo de crédito.

```java
AsientoContable asiento = servicioContable.automatico(
        idUsuarioAutenticado, fechaHora, glosa, referencia, lineas);
Long idAsiento = asiento.getIdAsiento();
```

Cada `LineaContable(Integer idCuentaContable, BigDecimal debe, BigDecimal haber)` lleva cero en un lado y un importe positivo en el otro. Se admiten varias líneas por lado, con total Debe = Haber > 0. El llamador asigna la FK de desembolso o pago y persiste sus cambios antes de finalizar la misma transacción. Debe propagar los errores para que se revierta todo. Las transiciones y la política de cobro desde VENCIDO de la figura 5 pertenecen a créditos.

Para crear, liberar o cambiar una garantía hay que bloquear primero la misma cuenta y revalidar sus condiciones. La lectura provisional une `SolicitudCredito.id_cuenta_garantia` y `Credito.id_solicitud`. Bloquea aportes con monto pignorado o crédito VIGENTE o VENCIDO. Confirmar con Kevin cuándo se constituye una garantía en APROBADO. Probar la carrera entre constitución y retiro al integrar M4.

### Christian y equipo

- Se conservan Socio y Cuenta. Los dos métodos de bloqueo añadidos a CuentaRepository permiten a CuentaService.cambiarEstado y ServicioMovimiento serializar cierre y operación. La prueba fuerza una espera y comprueba que el cierre ve el saldo confirmado. Los errores compartidos cubren parámetros ausentes o inválidos y acceso denegado.
- Se usa el día civil de la JVM. El tope se acumula por cuenta de ahorro. Confirmar alcance por socio o ventanilla, zona operativa y calendario. El saldo retirable de cada tipo se obtiene de su historial para impedir que un tipo libre permita retirar fondos restringidos. Confirmar saldos migrados y retiros parciales con el reglamento del anexo C. Una liquidación requiere `LiquidacionAutorizada.verificar` del servidor, sin consumir permisos en la previsualización.
- Cada secuencia BIGSERIAL existente genera un identificador y su número visible. Puede haber saltos tras una reversión. Validar que los datos previos usen la misma convención antes de desplegar. Se guarda asiento con detalles, se actualiza cuenta, se inserta movimiento con FK única y se registra auditoría antes del commit. El controlador recibe el comprobante si la transacción termina correctamente.
- El cierre usa la propuesta de la SDD, tabla 2. Un evento de bitácora por día, identificado por `LocalDate.toEpochDay()`, queda protegido por índice único y bloqueo transaccional. Como medida de consistencia se rechazan cierres futuros y nuevos asientos de jornadas cerradas. Validar esta interpretación y la reapertura con el equipo. Se protege el reverso administrativo contra duplicados y se invierten líneas en fecha actual. Un reverso automático aislado produciría diferencias con el saldo o el crédito. Falta definir la operación compensatoria de dominio.
- El README original aún numera las tareas de Kevin como #5 y #6. GitHub muestra #6 y #7. La corrección del README queda para su responsable.

## Base de datos y despliegue

En una base nueva aplicar el [DDL original](../db/DDL_SistemaCajasAhorro_Grupo06.sql) y luego [los índices](../db/indices_financieros.sql). En una base ya inicializada aplicar solo el segundo archivo tras revisar los datos existentes. No borrar volúmenes. La protección de BD es explícita y separada del inicio de Docker.

Un propietario puede aplicar [el script de privilegios](../db/seguridad/rol_financiero.sql) mediante `psql -v ON_ERROR_STOP=1 -v rol=nombre_del_rol -f db/seguridad/rol_financiero.sql` sobre una base seleccionada. El rol debe ser independiente, sin propiedad, superusuario ni privilegios heredados que anulen la restricción. El script concede permisos de este módulo incluyendo UPDATE de una columna para los bloqueos compartidos. Revisar con el equipo los privilegios de otros módulos. Configurar el datasource con ese rol mediante variables del entorno. La cuenta propietaria del Compose de desarrollo no demuestra inmutabilidad.

Para el arranque local se mantiene el procedimiento del repositorio. En despliegue vincular TLS al servidor o a un proxy confiable. La verificación local utilizó certificado temporal y `SERVER_SSL_ENABLED_PROTOCOLS=TLSv1.2,TLSv1.3`. No se guardan certificados, claves ni credenciales. El perfil HTTP de desarrollo no debe exponerse a Internet.
