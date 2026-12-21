# Guía de pruebas en Swagger · Configuración y seguridad

**Issue #3 · RF-001 a RF-004, RF-007 · RNF-SEG-01, 02 y 04 · Integración con Movimientos y Contabilidad (sección 11)**

Recorrido paso a paso para comprobar el módulo desde Swagger. Cada paso indica qué enviar y qué respuesta esperar. Se recomienda probar en este orden.

## 0. Preparar el entorno

```bash
docker compose down -v     # opcional: base limpia, para que los id coincidan con esta guía
docker compose up -d
./mvnw spring-boot:run     # en Windows: mvnw.cmd spring-boot:run
```

En la consola deben aparecer estos mensajes:

```
Perfiles base creados
Usuario 'admin' creado...
Usuarios de prueba creados (solo desarrollo): cajero, comite, contador, gerente
Plan de cuentas de ejemplo creado (20 cuentas)
Parámetros de ejemplo creados, vigentes desde 2026-01-01
Tipos de aportación de ejemplo creados
```

Abrir `http://localhost:8080/swagger-ui.html`.

**Datos de prueba** (se cargan solo si las tablas están vacías y `app.datos-demo=true`):

| Usuario | Clave | Perfil | id |
|---|---|---|---|
| admin | Admin2026 | ADMINISTRADOR | 1 |
| cajero | Demo2026 | CAJERO | 2 |
| comite | Demo2026 | COMITE_CREDITO | 3 |
| contador | Demo2026 | CONTADOR | 4 |
| gerente | Demo2026 | GERENCIA | 5 |

> Los id de las cuentas contables que se usan abajo corresponden a una base limpia. Si no coinciden, consúltelos en `GET /api/plan-cuentas/arbol`.

## 1. Sin sesión: 401

| Paso | Petición | Resultado esperado |
|---|---|---|
| 1.1 | `GET /api/usuarios` sin pulsar Authorize | **401** `"Debe iniciar sesión: el token falta, no es válido o ya expiró"` |

## 2. Iniciar sesión como administrador

| Paso | Petición | Resultado esperado |
|---|---|---|
| 2.1 | `POST /api/auth/login` con `{"nombreUsuario":"admin","clave":"Admin2026"}` | **200** con `token`, `expiraEn` (10 min) y la lista de `permisos` |
| 2.2 | Copiar el `token` (sin comillas), pulsar **Authorize**, pegarlo y pulsar *Authorize* | El candado queda cerrado |
| 2.3 | `GET /api/auth/yo` | **200** con perfil `ADMINISTRADOR` y sus permisos |
| 2.4 | `POST /api/auth/renovar` | **200** con un token nuevo y `expiraEn` 10 minutos más tarde |

Swagger recuerda el token al recargar la página. Si pasan 10 minutos sin renovar, todas las rutas responden 401 y hay que repetir 2.1 y 2.2.

## 3. Usuarios (RF-001)

| Paso | Petición | Resultado esperado |
|---|---|---|
| 3.1 | `GET /api/usuarios` | **200** con los 5 usuarios, **sin** clave ni hash |
| 3.2 | `POST /api/usuarios` con el JSON de abajo | **201**, estado `ACTIVO` |
| 3.3 | Repetir 3.2 igual | **409** `"El nombre de usuario ya está en uso"` |
| 3.4 | Repetir 3.2 con `"claveTemporal":"abc"` | **400**: la clave debe tener 8 caracteres o más, con letras y números |
| 3.5 | Repetir 3.2 con `"cedula":"0100000000"` | **400**: cédula inválida |
| 3.6 | `PATCH /api/usuarios/1/estado` con `{"estado":"INACTIVO"}` | **409** `"No puede cambiar el estado de su propio usuario"` |

```json
{
  "nombres": "María Pérez",
  "cedula": "0100000058",
  "nombreUsuario": "mperez",
  "correo": "mperez@cajaahorro.local",
  "idPerfil": 2,
  "claveTemporal": "Temporal2026"
}
```

## 4. Perfiles y permisos (RF-002)

| Paso | Petición | Resultado esperado |
|---|---|---|
| 4.1 | `GET /api/perfiles` | **200** con los 5 perfiles y su matriz `{"SOCIOS":["CONSULTAR",...]}` |
| 4.2 | `GET /api/perfiles/catalogo-permisos` | **200** con los 9 módulos y las 6 acciones |
| 4.3 | `PATCH /api/perfiles/2/estado` con `{"estado":"INACTIVO"}` | **409**: el perfil tiene usuarios activos |
| 4.4 | `PUT /api/perfiles/1` con `{"nombre":"Administrador","permisos":{"USUARIOS":["CONSULTAR"]}}` | **409**: es el único perfil que puede administrar usuarios |
| 4.5 | `GET /api/perfiles/1/inexistente` | **404** `"La ruta solicitada no existe"` |

## 5. Plan de cuentas (RF-003)

| Paso | Petición | Resultado esperado |
|---|---|---|
| 5.1 | `GET /api/plan-cuentas/arbol` | **200** con los grupos 1 a 5 y sus subcuentas anidadas |
| 5.2 | `POST /api/plan-cuentas` con `{"codigo":"110301","nombre":"Banco del Barrio","idCuentaPadre":4}` | **201**, `nivel` 4 y naturaleza `ACTIVO` heredada de 1103 |
| 5.3 | `POST` con `{"codigo":"210101","nombre":"Mal ubicada","idCuentaPadre":4}` | **409**: el código debe empezar con el del padre (1103) |
| 5.4 | `POST` con `{"codigo":"6","nombre":"Otra","naturaleza":"ACTIVO"}` | **409**: según el CUC-SEPS, el grupo 6 no corresponde a ACTIVO |
| 5.5 | `DELETE /api/plan-cuentas/{id de 5.2}` | **204**: la cuenta no tenía uso |
| 5.6 | `DELETE /api/plan-cuentas/3` (Caja) | **409**: es contrapartida de otras cuentas, puede inactivarla |
| 5.7 | `PATCH /api/plan-cuentas/2/estado` con `{"estado":"INACTIVO"}` | **409**: primero hay que inactivar sus subcuentas activas |
| 5.8 | `POST` con `{"codigo":"110101","nombre":"Caja chica","idCuentaPadre":3}` | **409**: Caja es contrapartida de otras cuentas, no se le agregan subcuentas |
| 5.9 | `PUT /api/plan-cuentas/12` con `{"codigo":"3103","nombre":"Aportes de socios","idCuentaPadre":11,"idContrapartida":2}` | **409**: la contrapartida debe ser de último nivel (11 tiene subcuentas) |

Para verificar el bloqueo **por asientos** se necesitan asientos en el Libro Diario. Eso es posible cuando el módulo de Josué esté integrado: tras un depósito, `PUT /api/plan-cuentas/3` cambiando el código a `1109` responde **409** `"La cuenta tiene asientos contables: no se puede recodificar..."`, y cambiar solo el nombre responde **200**.

## 6. Parámetros versionados (RF-004, AD-05)

| Paso | Petición | Resultado esperado |
|---|---|---|
| 6.1 | `GET /api/parametros` | **200** con los 7 parámetros, vigentes desde el 1 de enero |
| 6.2 | `POST /api/parametros` con `{"codigo":"TASA_ACTIVA","valor":16}` | **201**, `fechaVigencia` = hoy |
| 6.3 | Repetir 6.2 con `"valor":16.5` | **409**: ya se registró un valor que rige desde hoy, programe desde mañana |
| 6.4 | `POST` con `{"codigo":"TASA_ACTIVA","valor":17,"fechaVigencia":"<mañana>"}` | **201** |
| 6.5 | `GET /api/parametros/TASA_ACTIVA/vigente` | **200**: `valor` 16 y `proximoValor` 17 desde mañana |
| 6.6 | `GET /api/parametros/TASA_ACTIVA/vigente?fecha=<mañana>` | **200**: `valor` 17 |
| 6.7 | `GET /api/parametros/TASA_ACTIVA/vigente?fecha=2026-02-01` | **200**: `valor` 15. **La versión anterior se conserva** |
| 6.8 | `GET /api/parametros/TASA_ACTIVA/historial` | **200**: las 3 versiones (17, 16 y 15) |
| 6.9 | `POST` con `{"codigo":"TASA_MORA","valor":2,"fechaVigencia":"2026-01-02"}` | **409**: los cambios no son retroactivos |
| 6.10 | `POST` con `{"codigo":"TASA_ACTIVA","valor":120,"fechaVigencia":"<pasado mañana>"}` | **409**: una tasa no puede superar el 100 % |
| 6.11 | `GET /api/parametros/TASA_X/vigente` | **400** `"Parámetro inválido"` |

## 7. Tipos de aportación (RF-007)

| Paso | Petición | Resultado esperado |
|---|---|---|
| 7.1 | `GET /api/tipos-aportacion?soloActivos=true` | **200** con los 3 tipos de ejemplo |
| 7.2 | `POST /api/tipos-aportacion` con el JSON de abajo | **201** |
| 7.3 | Repetir 7.2 con `"nombre":"Otra","idCuentaContable":3` (Caja) | **409**: la cuenta debe ser de Patrimonio o de Ingresos |
| 7.4 | Repetir 7.2 con `"nombre":"Otra","periodicidad":"UNICA"` | **409**: la categoría ORDINARIA requiere periodicidad MENSUAL, TRIMESTRAL, SEMESTRAL o ANUAL |
| 7.5 | `PATCH /api/tipos-aportacion/{id de 7.2}/estado` con `{"estado":"INACTIVO"}` | **200** |
| 7.6 | Repetir 7.1 | El tipo inactivo ya no aparece. Con `soloActivos=false` sí aparece |

```json
{
  "nombre": "Aportación trimestral",
  "categoria": "ORDINARIA",
  "periodicidad": "TRIMESTRAL",
  "montoMinimo": 25.00,
  "esMontoFijo": true,
  "permiteRetiro": false,
  "idCuentaContable": 12
}
```

## 8. El Cajero recibe 403 en Configuración (RF-002, RNF-SEG-02)

| Paso | Petición | Resultado esperado |
|---|---|---|
| 8.1 | **Authorize → Logout**. Luego `POST /api/auth/login` con `{"nombreUsuario":"cajero","clave":"Demo2026"}` y poner ese token en **Authorize** | **200** |
| 8.2 | `GET /api/usuarios` | **403** `"No tiene permiso para realizar esta acción con su perfil"` |
| 8.3 | `POST /api/perfiles` con cualquier JSON | **403** |
| 8.4 | `POST /api/parametros` con `{"codigo":"TASA_ACTIVA","valor":20}` | **403** |
| 8.5 | `GET /api/plan-cuentas` | **403** |
| 8.6 | `POST /api/tipos-aportacion` | **403** |
| 8.7 | `GET /api/tipos-aportacion?soloActivos=true` | **200**: en ventanilla sí los consulta |
| 8.8 | `GET /api/socios` | **200**: su módulo de trabajo |

Opcional: con `contador` / `Demo2026`, `GET /api/plan-cuentas` responde **200** y `GET /api/usuarios` responde **403**.

## 9. Bloqueo tras 5 intentos fallidos (RNF-SEG-01)

| Paso | Petición | Resultado esperado |
|---|---|---|
| 9.1 | `POST /api/auth/login` con `{"nombreUsuario":"comite","clave":"Incorrecta1"}`, 4 veces | **401** `"Usuario o clave incorrectos"` |
| 9.2 | El 5.º intento | **423** `"Usuario bloqueado por 5 intentos fallidos. Intente nuevamente después de las HH:mm"` |
| 9.3 | Login con la clave **correcta** `Demo2026` | **423**: bloqueado aunque la clave sea correcta |
| 9.4 | Como `admin`: `PATCH /api/usuarios/3/desbloqueo` | **200** con `intentosFallidos` 0 y `bloqueadoHasta` vacío |
| 9.5 | Repetir el login de 9.3 | **200** |

Sin el paso 9.4, el usuario vuelve a entrar solo cuando pasan 15 minutos.

## 10. Cambio de clave y hash (RNF-SEG-04)

| Paso | Petición | Resultado esperado |
|---|---|---|
| 10.1 | Como `admin`: `POST /api/auth/cambiar-clave` con `{"claveActual":"Admin2026","claveNueva":"NuevaClave2026"}` | **204** |
| 10.2 | Login con la clave anterior | **401** |

## 11. Movimientos y Contabilidad con cada perfil (integración)

Comprueba que el módulo financiero usa el login y los permisos de RF-002, y las cuentas del plan de cuentas. Cada paso indica con qué usuario hacer login y poner el token en **Authorize**. `<hoy>` es la fecha actual (`AAAA-MM-DD`) y `<mes>` el mes actual (`AAAA-MM`).

**Preparar un socio y sus cuentas** (como `cajero`):

| Paso | Petición | Resultado esperado |
|---|---|---|
| 11.1 | `POST /api/socios` con el JSON de abajo | **201**. Anotar `idSocio` |
| 11.2 | `POST /api/cuentas` con `{"idSocio":<idSocio>,"tipoCuenta":"AHORRO_VISTA"}` | **201**. Anotar el `numeroCuenta` de ahorros |
| 11.3 | `POST /api/cuentas` con `{"idSocio":<idSocio>,"tipoCuenta":"APORTACION"}` | **201**. Anotar el `numeroCuenta` de aportaciones |

```json
{
  "cedula": "0100000074",
  "nombres": "Ana",
  "apellidos": "Torres",
  "fechaNacimiento": "1990-05-10",
  "direccion": "Calle 1",
  "telefono": "0991234567",
  "correo": "ana@correo.ec"
}
```

**Ventanilla** (RF-008 a RF-011, como `cajero`):

| Paso | Petición | Resultado esperado |
|---|---|---|
| 11.4 | `POST /api/movimientos/ahorros/depositos` con `{"numeroCuenta":"<ahorros>","monto":100,"confirmar":false}` | **200**: resumen previo, sin `numeroComprobante` |
| 11.5 | Lo mismo con `"confirmar":true` | **200** con `numeroComprobante` y `numeroAsiento`. Anotar el comprobante |
| 11.6 | `POST /api/movimientos/ahorros/retiros` con `{"numeroCuenta":"<ahorros>","monto":30,"concepto":"Retiro en ventanilla","confirmar":true}` | **200** |
| 11.7 | Retiro de `1000` | **409** `"El monto supera el saldo disponible"` |
| 11.8 | Depósito de `1000` y luego retiro de `600` | **409** `"El retiro supera el límite diario acumulado"` (límite 500) |
| 11.9 | `POST /api/movimientos/aportaciones/depositos` con `{"numeroCuenta":"<aportaciones>","monto":10,"idTipoAportacion":2,"periodo":"<mes>","confirmar":true}` | **200** |
| 11.10 | Lo mismo con `"monto":12` | **409** `"El monto incumple el mínimo o valor fijo del tipo"` |
| 11.11 | `POST /api/movimientos/aportaciones/retiros` con `{"numeroCuenta":"<aportaciones>","monto":10,"idTipoAportacion":2,"concepto":"Retiro","confirmar":true}` | **409** `"El tipo exige una liquidación autorizada"`: el tipo no admite retiro (RF-011) |
| 11.12 | `GET /api/movimientos/comprobantes/<comprobante>?formato=PDF` | **200**: descarga el PDF |

**Permisos por perfil** (RF-002 y RF-020):

| Paso | Usuario | Petición | Resultado esperado |
|---|---|---|---|
| 11.13 | `gerente` | Depósito de 11.5 | **403** |
| 11.14 | `comite` | `GET /api/movimientos/comprobantes/<comprobante>` | **403** |
| 11.15 | `contador` | `GET /api/reportes/libro-diario?desde=<hoy>&hasta=<hoy>` | **200**, con `totalDebe` igual a `totalHaber` |
| 11.16 | `gerente` | Lo mismo con `&formato=XLSX` | **200**: descarga el Excel |
| 11.17 | `cajero` y `comite` | Consulta de 11.15 | **403**: el Libro Diario es del Contador, el Auditor y la Gerencia |

**Contabilidad** (RF-018 y RF-019):

| Paso | Usuario | Petición | Resultado esperado |
|---|---|---|---|
| 11.18 | `cajero` | `POST /api/contabilidad/asientos` con el JSON de abajo | **403** |
| 11.19 | `contador` | Lo mismo | **201**. Anotar `idAsiento` |
| 11.20 | `contador` | `POST /api/contabilidad/asientos/<idAsiento>/reverso` | **201** |
| 11.21 | `gerente` | `POST /api/contabilidad/cierre-diario` con `{"fecha":"<hoy>"}` | **403** |

```json
{
  "fecha": "<hoy>",
  "glosa": "Ajuste administrativo de prueba",
  "referencia": "AJ-1",
  "lineas": [
    {"idCuentaContable": 20, "debe": 5, "haber": 0},
    {"idCuentaContable": 3, "debe": 0, "haber": 5}
  ]
}
```

En una base limpia, la cuenta 3 es `1101 Caja` y la 20 es `5690 Otros ingresos`.

## 12. Revisar la base de datos

```bash
docker compose exec postgres psql -U grupo06 -d cajaahorro
```

```sql
-- Las claves se guardan solo como hash BCrypt ($2a$10$...)
SELECT nombre_usuario, clave_hash, intentos_fallidos, bloqueado_hasta FROM usuario;

-- Bitácora: cada cambio con su usuario, fecha y valor anterior y nuevo
SELECT fecha_hora, id_usuario, accion, entidad_afectada, valor_previo, valor_nuevo
FROM bitacoraauditoria ORDER BY id_bitacora DESC LIMIT 15;

-- Versiones del parámetro: ninguna fila anterior se modificó
SELECT codigo, valor, fecha_vigencia, id_usuario FROM parametro WHERE codigo = 'TASA_ACTIVA' ORDER BY fecha_vigencia;

-- Asientos de la sección 11: depósito = Debe 1101 Caja / Haber 2101; retiro, al revés
SELECT a.numero_asiento, p.codigo, p.nombre, d.debe, d.haber
FROM asientocontable a JOIN detalleasiento d USING (id_asiento) JOIN plancuentas p USING (id_cuenta_contable)
ORDER BY a.id_asiento, d.debe DESC;

-- Partida doble: debe devolver 0
SELECT count(*) FROM (SELECT id_asiento FROM detalleasiento GROUP BY id_asiento HAVING sum(debe) <> sum(haber)) x;
```
