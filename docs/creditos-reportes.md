# Créditos y reportes · Grupo 06

**Kevin Alexis Mendez Pelaez · [Issue #6](https://github.com/cris-nau/cajas-ahorro-grupo06/issues/6) · T02.03**

Cubre RF-013 a RF-017 (Módulo 4: Créditos) y RF-021 y RF-022 (Módulo 6: Reportes). Reutiliza `ServicioContable.automatico` de Josué (RF-018) y la seguridad por perfil de Edwin (RF-002).

## Arquitectura

| Capa | Clases |
|---|---|
| Controlador | `CreditoController`, `ReportesController` |
| Servicio | `ServicioCredito`, `ServicioReportes`, `ConfiguracionCredito` |
| Repositorio | `CreditoRepository` (JPA y SQL), `ReporteRepository` (SQL parametrizado, solo lectura) |
| Modelo | `SolicitudCredito`, `Credito`, `CuotaAmortizacion`, `TablaAmortizacion`, `CalculoMora` y los enums de estado |

Cada escritura es una sola transacción (AD-02). El desembolso y el pago crean su asiento con `ServicioContable.automatico`, que exige una transacción activa (`MANDATORY`). Si algo falla, no queda ni el cambio en el crédito ni el asiento.

## Endpoints

| Método y ruta | RF | Permiso | Qué hace |
|---|---|---|---|
| `POST /api/creditos/solicitudes` | 013 | CREDITOS:REGISTRAR | Registra la solicitud en `PENDIENTE_EVALUACION` |
| `GET /api/creditos/solicitudes?estado=` | 013 | CREDITOS:CONSULTAR | Bandeja del Comité |
| `GET /api/creditos/solicitudes/{numero}/evaluacion` | 014 | CREDITOS:CONSULTAR | Saldos de ahorro y aportación, historial y tasa vigente |
| `POST /api/creditos/solicitudes/{numero}/resolucion` | 014, 015 | **CREDITOS:APROBAR** (solo Comité) | Aprueba o rechaza con dictamen. Si aprueba, crea el crédito y su tabla |
| `GET /api/creditos?cedula=&estado=` | — | CREDITOS:CONSULTAR | Lista de créditos |
| `GET /api/creditos/{numero}` | 015 | CREDITOS:CONSULTAR | Crédito con su tabla de amortización |
| `GET /api/creditos/{numero}/tabla-amortizacion?formato=PDF\|XLSX` | 015 | CREDITOS:CONSULTAR | Tabla imprimible |
| `POST /api/creditos/{numero}/desembolso` | 016 | CREDITOS:REGISTRAR | Entrega en efectivo o acreditación en la cuenta de ahorro |
| `POST /api/creditos/{numero}/pagos` | 017 | CREDITOS:REGISTRAR | Cobra las siguientes N cuotas con mora |
| `GET /api/reportes/historial-ahorros` | 021 (a) | REPORTES:CONSULTAR | Saldo inicial, movimientos y saldo al corte |
| `GET /api/reportes/resumen-aportaciones` | 021 (b) | REPORTES:CONSULTAR | Por tipo: saldo inicial, aportado, retirado y saldo neto |
| `GET /api/reportes/cartera-creditos` | 022 | REPORTES:CONSULTAR | Cartera con capital, intereses, mora y totales |

Los reportes aceptan `formato=JSON` (predeterminado), `PDF` o `XLSX`. Los dos últimos exigen además REPORTES:EXPORTAR.

Desembolso y pago siguen el patrón de Josué: con `confirmar=false` devuelven el resumen para el modal de confirmación (RNF-USA-03) sin guardar nada, y con `confirmar=true` registran la operación.

## Reglas implementadas

- **RF-013.** El socio debe estar `ACTIVO`, sin otra solicitud pendiente y sin cuotas vencidas. El monto no puede superar `MONTO_MAXIMO_CREDITO` y el plazo (en meses) no puede superar `PLAZO_MAXIMO_CREDITO`. El garante debe ser otro socio activo. La cuenta de garantía debe estar activa y ser del socio o del garante. La solicitud no toca la cartera ni el Libro Diario.
- **RF-014.** Solo el perfil con CREDITOS:APROBAR resuelve. El filtro lo exige y el servicio lo vuelve a comprobar. El dictamen es obligatorio (10 a 500 caracteres). Quien registró la solicitud no puede resolverla, y una solicitud resuelta queda bloqueada. El monto aprobado puede ser menor que el solicitado, nunca mayor. La resolución queda en la bitácora con el valor anterior y el nuevo.
- **RF-015.** Usa el método francés (cuota fija) con `BigDecimal` y redondeo medio hacia arriba al centavo (RD-01). La última cuota absorbe la diferencia de redondeo, así que el capital suma exactamente el monto y el saldo final es USD 0.00. El crédito guarda la tasa vigente al aprobarse (AD-05).
- **RF-016.** Solo se desembolsa un crédito `APROBADO`, una vez; `id_asiento_desembolso` además es UNIQUE en el DDL. El asiento es Debe *Cartera* y Haber *Caja* (efectivo) o *Depósitos a la vista* (acreditación). En la acreditación también se suma el saldo a la cuenta y se registra el movimiento de depósito, que aparece en el Historial de Ahorros. Los vencimientos se fijan desde la fecha real de entrega.
- **RF-017.** Se cobran las cuotas en orden cronológico. Si una cuota se paga después de su vencimiento, la mora es capital × `TASA_MORA` × días / 36 000 (año de 360 días). El asiento es Debe *Caja* por el total y Haber *Cartera* (capital), *Intereses* y *Mora*. Cada pago descuenta el capital exacto, y al pagar la última cuota el crédito pasa a `CANCELADO`. El recibo es `REC-<número de asiento>`.
- **Figura 5.** Solicitud: `PENDIENTE_EVALUACION → APROBADO | RECHAZADO`. Crédito: `APROBADO → VIGENTE → VENCIDO ⇄ VIGENTE → CANCELADO`. Cuota: `PENDIENTE → VENCIDA → PAGADA`. El paso a VENCIDO se evalúa al cobrar, y la cartera lo reconstruye a la fecha de corte.
- **Concurrencia.** Resolver, desembolsar y pagar bloquean la fila de la solicitud o del crédito (`SELECT … FOR UPDATE`). El desembolso bloquea también la cuenta de ahorro y la de garantía, con el mismo bloqueo que usan depósitos y retiros.

## Mapeo contable

Está en `application.properties` y usa los códigos del plan de cuentas de ejemplo de Edwin. Si alguna cuenta no existe o está inactiva, la operación responde 409 y no se contabiliza nada.

```properties
app.contable.cuenta-caja=1101
app.contable.cuenta-cartera=1402
app.contable.cuenta-ahorros=2101
app.contable.cuenta-intereses-credito=5104
app.contable.cuenta-mora-credito=5104
```

## Reportes

- **Historial de Ahorros:** saldo inicial (saldo posterior del último movimiento anterior al período) + ingresos − egresos = saldo al corte. Si el período llega a hoy, `cuadraConSaldoActual` lo compara con el saldo de la cuenta (criterio de RF-021).
- **Resumen de Aportaciones:** lo mismo por tipo de aportación: saldo inicial + aportado − retirado = saldo neto.
- **Cartera de Créditos:** créditos desembolsados en el rango y reconstruidos a la fecha de corte (el fin del rango, o hoy si el rango termina en el futuro). Una cuota cuenta como pagada si se pagó hasta el corte. Para cada crédito se cumple capital pendiente + intereses pendientes = total de cuotas pendientes (el DDL lo asegura con `total_cuota = capital + interes`). La cartera vencida es el capital de las cuotas impagas ya vencidas.

## Cómo probar en Swagger

Con la base limpia (`docker compose down -v && docker compose up -d`) y `app.datos-demo=true`:

1. Inicia sesión como `cajero` / `Demo2026` y pulsa **Authorize**. Crea un socio (`POST /api/socios`), ábrele una cuenta `AHORRO_VISTA` (`POST /api/cuentas`) y anota su número.
2. `POST /api/creditos/solicitudes`:
   ```json
   {"cedula":"<cédula del socio>","monto":1200,"numeroCuotas":12,"frecuencia":"MENSUAL","destino":"Capital de trabajo"}
   ```
   Respuesta **201**, estado `PENDIENTE_EVALUACION`. Con `"monto":6000` responde **409** (supera USD 5000).
3. Con el mismo cajero, `POST /api/creditos/solicitudes/{numero}/resolucion` responde **403**: el cajero no es Comité.
4. Inicia sesión como `comite`, consulta `GET .../evaluacion` y luego resuelve:
   ```json
   {"decision":"APROBADO","dictamen":"Cumple capacidad de pago y antigüedad"}
   ```
   La respuesta trae `numeroCredito`. `GET /api/creditos/{numero}` muestra 12 cuotas y la última con `saldoCapital` 0.00. Repetir la resolución responde **409**.
5. Vuelve a `cajero`. Envía `POST /api/creditos/{numero}/desembolso` con `{"modalidad":"ACREDITACION","numeroCuentaAhorro":"AHO-…","confirmar":false}` (resumen) y luego con `true`. El crédito queda `VIGENTE`, la cuenta sube USD 1200 y el Libro Diario muestra el asiento. Desembolsar otra vez responde **409**.
6. `POST /api/creditos/{numero}/pagos` con `{"cuotas":1,"confirmar":true}` devuelve el recibo. Con `{"cuotas":11,"confirmar":true}` el crédito pasa a `CANCELADO`.
7. Como `gerente`, prueba `GET /api/reportes/cartera-creditos?desde=2026-01-01&hasta=2026-12-31`, `historial-ahorros?numeroCuenta=AHO-…&desde=…&hasta=…` y `formato=PDF`.

> Desde el PR #12, las rutas de Movimientos (depósitos y retiros) también funcionan con el login: los adaptadores `SeguridadFinancieraJwt` y `ConfiguracionMovimientoPlanCuentas` las conectan con los permisos y el plan de cuentas. El desembolso y los pagos de créditos usan `UsuarioActual` directamente.

## Pruebas

| Clase | Qué verifica |
|---|---|
| `model/TablaAmortizacionTest` | 12, 60, 120 y 360 cuotas: el capital suma el monto, el saldo final es 0.00 y total = capital + interés. También el redondeo, los vencimientos, los rechazos, la mora y el plazo en meses |
| `model/CreditoTest` | Transiciones de la Figura 5: dictamen obligatorio, solicitud bloqueada, desembolso único, VIGENTE ⇄ VENCIDO y CANCELADO |
| `service/ServicioCreditoTest` | Topes de RF-004, solo el Comité resuelve, el rechazo no crea crédito, asientos cuadrados de desembolso y pago, mora y cancelación |

```bash
./mvnw test -Dtest='TablaAmortizacionTest,CreditoTest,ServicioCreditoTest'
```

Las consultas SQL de los reportes se probaron contra el DDL en PostgreSQL 16 con datos de prueba: cortes antes, durante y después de un atraso, un crédito cancelado y los filtros por estado y por tipo.

## Decisiones pendientes de confirmar con la caja

| Tema | Decisión tomada |
|---|---|
| Método de amortización (Anexo C de la SRS) | Francés (cuota fija) |
| Base de la mora | Año comercial de 360 días, sobre el capital de la cuota vencida |
| Tasa de mora | La vigente al momento del cobro (el DDL no la guarda por crédito) |
| Cobro de créditos VENCIDO | Permitido, como propone la Tabla 4 del SDD |
| Pagos parciales | No: se paga un número entero de cuotas |
| Varios garantes | Se admite un garante y una cuenta de garantía, como define el DDL |
| Saldo pignorado | No se modifica. La cuenta de garantía queda protegida por la regla de Josué, que bloquea retiros si la cuenta garantiza un crédito VIGENTE o VENCIDO |

Para el rol de aplicación en producción hay que ejecutar `db/seguridad/rol_creditos.sql` después de `rol_financiero.sql`.
