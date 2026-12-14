# Seguridad · Grupo 06

**Edwin Alejandro Angamarca Avendaño · [Issue #3](https://github.com/cris-nau/cajas-ahorro-grupo06/issues/3) · T02.03**

Cubre RF-001 (usuarios), RF-002 (perfiles y permisos), RNF-SEG-01 (clave y bloqueo) y RNF-SEG-04 (hash BCrypt).

## Cómo probar desde Swagger

1. Ejecutar `POST /api/auth/login` con `{"nombreUsuario":"admin","clave":"Admin2026"}`.
2. Copiar el `token` de la respuesta, pulsar **Authorize** y pegarlo.
3. El token dura 10 minutos. Al vencer, todas las rutas responden 401 y hay que iniciar sesión de nuevo.

Al arrancar con la base vacía se crean los 5 perfiles base y el usuario `admin`. En desarrollo (`app.datos-demo=true`) también se crean `cajero`, `comite`, `contador` y `gerente`, todos con la clave `Demo2026`. **Solo para desarrollo:** en producción hay que definir `ADMIN_CLAVE`, `JWT_SECRETO` y `DATOS_DEMO=false`.

## Respuestas de seguridad

| Código | Cuándo |
|---|---|
| 401 | Falta el token, está alterado o venció; o el usuario o la clave son incorrectos |
| 403 | El perfil no tiene el permiso, o el usuario o su perfil están inactivos |
| 423 | Usuario bloqueado 15 minutos tras 5 claves incorrectas seguidas |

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

La fuente es `config/PerfilesBase.java`. Después de la carga inicial, el administrador edita la matriz con `PUT /api/perfiles/{id}`. Los cambios se aplican desde el siguiente inicio de sesión.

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

## Integración con Movimientos (PR #9, Josué)

Hay que implementar `SeguridadFinanciera` con `UsuarioActual` y esta traducción:

| AccionFinanciera | Permiso |
|---|---|
| DEPOSITAR_AHORRO, RETIRAR_AHORRO, DEPOSITAR_APORTACION, RETIRAR_APORTACION | MOVIMIENTOS:REGISTRAR |
| EXPORTAR_COMPROBANTE | MOVIMIENTOS:EXPORTAR |
| REGISTRAR_ASIENTO | CONTABILIDAD:REGISTRAR |
| REVERSAR_ASIENTO | CONTABILIDAD:REVERSAR |
| CERRAR_DIA | CONTABILIDAD:APROBAR |
| CONSULTAR_DIARIO | REPORTES:CONSULTAR |
| EXPORTAR_DIARIO | REPORTES:EXPORTAR |
| CONSULTAR_SALDO | Pendiente: requiere la credencial del canal del socio (RF-012) |
