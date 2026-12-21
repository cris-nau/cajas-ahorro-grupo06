# Seguridad · Grupo 06

**Edwin Alejandro Angamarca Avendaño · [Issue #3](https://github.com/cris-nau/cajas-ahorro-grupo06/issues/3) · T02.03**

Cubre RF-001 (usuarios), RF-002 (perfiles y permisos), RNF-SEG-01 (clave y bloqueo) y RNF-SEG-04 (hash BCrypt).

## Cómo probar desde Swagger

1. Ejecutar `POST /api/auth/login` con `{"nombreUsuario":"admin","clave":"Admin2026"}`.
2. Copiar el `token` de la respuesta, pulsar **Authorize** y pegarlo.
3. El token dura 10 minutos. Mientras el usuario trabaja, el cliente llama a `POST /api/auth/renovar` y recibe un token nuevo de otros 10 minutos. Si pasan 10 minutos sin renovar, la sesión expira por inactividad (RNF-SEG-06): todas las rutas responden 401 y hay que iniciar sesión de nuevo.

La renovación vuelve a leer al usuario. Si fue desactivado o bloqueado no puede renovar, y los cambios en sus permisos se aplican en ese momento.

Al arrancar con la base vacía se crean los 5 perfiles base y el usuario `admin`. En desarrollo (`app.datos-demo=true`) también se crean `cajero`, `comite`, `contador` y `gerente`, todos con la clave `Demo2026`.

## Producción

Las credenciales de `application.properties` son públicas y solo sirven para desarrollo. Para desplegar:

```bash
export SPRING_PROFILES_ACTIVE=prod
export JWT_SECRETO='<32 caracteres aleatorios o más>'
export ADMIN_CLAVE='<clave inicial del admin>'   # solo se usa la primera vez
```

Con el perfil `prod`, la aplicación **no arranca** en estos casos:
- Falta `JWT_SECRETO`, o se usan el secreto o la clave de ejemplo, o `DATOS_DEMO` está activo (ver `config/ValidadorEntorno.java`).
- La base tiene usuarios `admin`, `cajero`, `comite`, `contador` o `gerente` activos con la clave publicada en el repositorio. Esto pasa si se reutiliza una base de desarrollo (ver `DatosIniciales.rechazarCuentasDeEjemplo`). Hay que cambiar sus claves, desactivarlos o usar una base nueva.

En desarrollo, los tres primeros casos solo muestran un aviso en la consola.

Además, en producción Swagger y `/v3/api-docs` están desactivados (responden 404) y no se imprime el SQL en la consola.

## Respuestas de seguridad

| Código | Cuándo |
|---|---|
| 401 | Falta el token, está alterado o venció; o el usuario o la clave son incorrectos |
| 403 | El perfil no tiene el permiso, o el usuario o su perfil están inactivos |
| 423 | Usuario bloqueado 15 minutos tras 5 claves incorrectas seguidas |

Además, el manejador global responde 404 a una ruta inexistente, 405 a un método no permitido y 409 si dos peticiones simultáneas intentan guardar el mismo dato único.

Para que nadie pueda averiguar qué usuarios existen, un usuario inexistente recibe el mismo mensaje que una clave incorrecta y la respuesta tarda lo mismo. Además, el login bloquea la fila del usuario mientras verifica, así que varios intentos simultáneos no pueden saltarse el límite de 5.

## Matriz de permisos

Los permisos tienen el formato `MODULO:ACCION`. Se guardan en `Perfil.permisos` y viajan en el claim `permisos` del token. Acciones: C consultar, R registrar, E editar, A aprobar, V reversar y X exportar.

| Módulo | Administrador | Cajero | Comité | Contador | Gerencia |
|---|---|---|---|---|---|
| USUARIOS | C R E | — | — | — | — |
| PARAMETROS | C R E | — | C | C | C |
| PLAN_CUENTAS | C R E | — | — | C R E | C |
| TIPOS_APORTACION | C R E | C | — | C R E | C |
| SOCIOS | C | C R E | C | C | C |
| MOVIMIENTOS | C | C R X | C | C X | C |
| CREDITOS | C | C R | C A | C | C |
| CONTABILIDAD | C | — | — | C R A V X | C |
| REPORTES | C X | C | C X | C X | C X |

La fuente es `config/PerfilesBase.java`. Después de la carga inicial, el administrador edita la matriz con `PUT /api/perfiles/{id}`. Los cambios se aplican en el siguiente inicio de sesión o renovación.

No se puede quitar `USUARIOS:EDITAR` al último perfil activo con usuarios activos que lo tiene, porque nadie podría recuperar el acceso.

## Cómo protege un módulo sus rutas

Todo se declara en `config/SecurityConfig.java`, que es el filtro único de AD-04:

```java
porModulo(rutas, Modulo.CREDITOS, "/api/creditos/**");
```

Así GET exige `CREDITOS:CONSULTAR`, POST exige `CREDITOS:REGISTRAR` y PUT, PATCH o DELETE exigen `CREDITOS:EDITAR`. Una ruta que necesita otra acción se declara **antes** de su módulo:

```java
rutas.requestMatchers(HttpMethod.POST, "/api/creditos/*/aprobacion")
        .hasAuthority(Modulo.CREDITOS.permiso(Accion.APROBAR));
```

Una ruta que no se declara solo exige sesión iniciada.

Para conocer al usuario que opera hay que inyectar `UsuarioActual`, que ofrece `id()`, `perfil()`, `permisos()` y `tienePermiso("MODULO:ACCION")`. Para la auditoría está `BitacoraService.registrar(...)`, que se ejecuta dentro de la transacción de quien la llama.

## Integración con Movimientos y Contabilidad (RF-008 a RF-012, RF-018 a RF-020)

Las interfaces del módulo financiero están implementadas sobre este módulo:

- **`config/SeguridadFinancieraJwt`** implementa `SeguridadFinanciera`. Toma la identidad y los permisos del JWT y traduce cada acción financiera a la matriz de RF-002. Una acción exige **todos** los permisos de su fila:

| AccionFinanciera | Permisos | Perfiles base que la tienen |
|---|---|---|
| DEPOSITAR_AHORRO, RETIRAR_AHORRO, DEPOSITAR_APORTACION, RETIRAR_APORTACION | MOVIMIENTOS:REGISTRAR | Cajero |
| EXPORTAR_COMPROBANTE | MOVIMIENTOS:EXPORTAR | Cajero, Contador |
| REGISTRAR_ASIENTO | CONTABILIDAD:REGISTRAR | Contador |
| REVERSAR_ASIENTO | CONTABILIDAD:REVERSAR | Contador |
| CERRAR_DIA | CONTABILIDAD:APROBAR | Contador |
| CONSULTAR_DIARIO | CONTABILIDAD:CONSULTAR | Administrador, Contador, Gerencia |
| EXPORTAR_DIARIO | CONTABILIDAD:CONSULTAR y REPORTES:EXPORTAR | Administrador, Contador, Gerencia |
| CONSULTAR_SALDO | Credencial del socio (`CANAL_SOCIO:CONSULTAR_SALDO`) | Ningún perfil interno: solo el socio |

El Libro Diario (RF-020) es para el Contador, el Auditor y la Gerencia. Por eso exige `CONTABILIDAD:CONSULTAR` y no `REPORTES:CONSULTAR`, que también tienen el Cajero y el Comité.

- **`config/ConfiguracionMovimientoPlanCuentas`** implementa `ConfiguracionMovimiento`:
  - En ahorros usa la cuenta `app.contable.cuenta-ahorros` (2101). En aportaciones usa la cuenta del tipo de aportación.
  - El otro lado del asiento es la **contrapartida** de esa cuenta. En un depósito va al Debe la contrapartida (Caja) y al Haber la cuenta; en un retiro, al revés.
  - Si la cuenta o su contrapartida faltan o están inactivas, no hay mapeo y el movimiento se rechaza con 409.
  - El límite diario de retiro es el parámetro `LIMITE_DIARIO_RETIRO`.

## Canal web del socio (RF-012, RNF-SEG-05)

El socio no es un usuario interno y el DDL no guarda una clave para él. Por eso se identifica con una **credencial de consulta**: un JWT firmado por el sistema que emite ventanilla.

1. El cajero (`SOCIOS:REGISTRAR`) identifica al socio y ejecuta `POST /api/socios/{id}/credencial-consulta`. Solo se emite a un socio activo, y la emisión queda en la bitácora sin el token.
2. El token lleva el id y la cédula del socio, dura `app.jwt.socio-dias` (30 días) y su única autoridad es `CANAL_SOCIO:CONSULTAR_SALDO`.
3. Con ese token, el socio usa `POST /api/consulta/saldo`. `ServicioWebConsulta` exige que la cédula sea la suya y la consulta solo encuentra sus propias cuentas.

| Caso | Respuesta |
|---|---|
| Sin token, o token de un socio que ya se inactivó | 401 |
| Token de un usuario interno, o cédula de otra persona | 403 |
| Cuenta que no es del socio | 404 sin datos |
| Más de 10 consultas por minuto desde la misma IP | 429 |

La credencial no abre ninguna ruta interna, ni siquiera `/api/auth/yo` ni `/api/auth/renovar`, porque esas rutas exigen una sesión de personal (`SecurityConfig`). Para revocarla antes de que venza hay que inactivar al socio, porque el DDL no tiene una tabla de credenciales.

`LiquidacionAutorizada` (RF-011, retiro de aportaciones no retirables por liquidación del socio) sigue sin implementación: mientras no exista, esos retiros se rechazan.
