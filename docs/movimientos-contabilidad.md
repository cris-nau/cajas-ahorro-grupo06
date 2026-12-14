# Movimientos y contabilidad · Issue #4

La SRS de T02.01 (§3 y §4) define las pruebas de aceptación. La SDD de T02.02 (§2–7, figuras 4 y 5) define el orden transaccional. El alcance es el backend de Josué Sáenz. RF-019 incluye las operaciones administrativas y el cierre. RF-020 exige PDF y XLSX además del JSON del issue.

| RF | Componente | Criterio por verificar | Prueba prevista |
|---|---|---|---|
| 008 | ServicioMovimiento | 500 + 100 = 600, asiento, recibo y bitácora o reversión total | MovimientoIT |
| 009 | ServicioMovimiento | Disponible, pignoración y acumulado con tope vigente bajo concurrencia | MovimientoIT |
| 010 | ServicioMovimiento | Tipo, socio activo, mínimo o monto fijo y período | MovimientoIT |
| 011 | ServicioMovimiento | Tipo retirable o liquidación autorizada, saldo y garantías | MovimientoIT |
| 012 | ServicioWebConsulta | Titular, 0/1/2/5 movimientos, orden y límite | ConsultaSaldoIT |
| 018 | ServicioContable | Partida doble, secuencia y transacción de origen | ServicioContableTest y MovimientoIT |
| 019 | ServicioContable | Reverso único, cierre validado y privilegios | ContabilidadIT y MovimientoIT |
| 020 | LibroDiarioService | Filtros cronológicos y totales idénticos | LibroDiarioIT |

La clase SeguridadFinanciera es el contrato de integración con RF-002. En ausencia del proveedor, las operaciones quedan denegadas. Las identidades de prueba solo se usan en src/test.
