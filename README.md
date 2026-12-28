# Sistema de Gestión de Cajas de Ahorro — Grupo 06

Backend del Sistema de Gestión de Cajas de Ahorro, desarrollado para la **Tarea T02.03 — Construcción de aplicación de software** de la asignatura Ingeniería de Software (Carrera de Computación, Universidad Politécnica Salesiana).

El sistema automatiza la operación financiera, administrativa y contable de una caja de ahorro comunitaria: socios, cuentas, aportaciones, ahorros, créditos, contabilidad automática en el Libro Diario y reportes. Se construye a partir de:

- **SRS** (Tarea T02.01): [`docs/T02_01_Grupo06_Naula_Christian.pdf`](docs/T02_01_Grupo06_Naula_Christian.pdf), con 22 requisitos funcionales (RF-001 a RF-022) y 38 requisitos no funcionales y restricciones de diseño.
- **SDD** (Tarea T02.02): [`docs/T02_02_Grupo06_NaulaChristian.pdf`](docs/T02_02_Grupo06_NaulaChristian.pdf), con la arquitectura en capas, el diagrama de clases, el DER, la secuencia y los estados.

## Integrantes

| Integrante | Responsabilidad en T02.03 |
|---|---|
| Naula Illescas Christian Santiago | Estructura del proyecto y Módulo Socios |
| Angamarca Avendaño Edwin Alejandro | Módulo Configuración y seguridad |
| Sáenz Arias Josué Gabriel | Movimientos y contabilidad |
| Mendez Pelaez Kevin Alexis | Créditos, reportes y documento final |

## Tareas y seguimiento

Las tareas se gestionan con **GitHub Issues** y el tablero **Projects** del repositorio. Cada integrante trabaja en su propia rama y entrega su parte mediante un Pull Request que cierra su Issue.

| Issue | Tarea | Requisitos | Responsable |
|---|---|---|---|
| #1 | Estructura del proyecto, Docker y Swagger | AD-01, RNF-USA-04 | Christian |
| #2 | Módulo Socios | RF-005, RF-006 | Christian |
| #3 | Configuración y seguridad | RF-001 a RF-004, RF-007 | Edwin |
| #4 | Movimientos y contabilidad | RF-008 a RF-012, RF-018 a RF-020 | Josué |
| #6 | Créditos y reportes | RF-013 a RF-017, RF-021, RF-022 | Kevin |
| #7 | PDF final y conclusiones | — | Kevin |

## Módulos del sistema

| Módulo | Alcance | Requisitos |
|---|---|---|
| 1. Configuración | Usuarios, perfiles (RBAC), plan de cuentas, parámetros y tipos de aportación | RF-001 a RF-004, RF-007 |
| 2. Socios | Registro del socio y apertura de cuentas de ahorro y aportación | RF-005, RF-006 |
| 3. Aportaciones y Ahorros | Depósitos, retiros y servicio web de saldo y de 0 a 3 últimos movimientos | RF-008 a RF-012 |
| 4. Créditos | Solicitud, aprobación, tabla de amortización, desembolso y pago de cuotas | RF-013 a RF-017 |
| 5. Ingresos y Egresos | Contabilización automática en el Libro Diario, reversos y cierre diario | RF-018, RF-019 |
| 6. Reportes | Libro Diario, Historial de Ahorros, Resumen de Aportaciones y Cartera de Créditos | RF-020 a RF-022 |

## Arquitectura

Se aplica la **arquitectura en capas** definida en la SDD (decisión AD-01), con el esquema modelo / repositorio / servicio / controlador:

```
Cliente (Swagger / navegador)
        │  HTTP / JSON
        ▼
controller   → recibe la petición, valida el DTO y responde
        ▼
service      → reglas de negocio de la SRS y límite transaccional (@Transactional)
        ▼
repository   → acceso a datos con Spring Data JPA
        ▼
model        → entidades JPA del modelo de dominio
        ▼
PostgreSQL   → base de datos relacional ACID
```

Decisiones de diseño aplicadas (SDD):

- **AD-01:** arquitectura en capas con despliegue web cliente-servidor.
- **AD-02:** cada movimiento y su asiento contable se guardan en la misma transacción ACID.
- **AD-05:** parámetros (tasas, topes, mora) versionados por fecha de vigencia.
- **AD-07:** montos con `BigDecimal` en Java y `DECIMAL(12,2)` en la base de datos; no se usa `float` ni `double`.
- **AD-08:** base de datos en contenedor Docker.

### Estructura del proyecto

```
cajas-ahorro-grupo06/
├── db/                         # DDL del modelo de datos (se carga al crear la base)
├── docs/                       # SRS (T02.01) y SDD (T02.02)
├── src/main/java/com/grupo06/cajaahorro/
│   ├── config/                 # Configuración general
│   ├── controller/             # Endpoints REST
│   ├── dto/                    # Objetos de entrada y salida
│   ├── exception/              # Excepciones y manejador global de errores
│   ├── model/                  # Entidades JPA
│   ├── repository/             # Repositorios Spring Data JPA
│   └── service/                # Lógica de negocio
├── src/main/resources/
│   └── application.properties
├── docker-compose.yml
└── pom.xml
```

## Tecnologías

- Java 21
- Spring Boot 4.0.10 (Spring Web MVC, Spring Data JPA, Validation)
- PostgreSQL 16 (en Docker)
- springdoc-openapi 3.0.x (Swagger UI)
- Lombok
- Maven

## Cómo ejecutar

### Requisitos previos

- Java 21
- Docker Desktop
- Git

### Pasos

1. Clonar el repositorio:
   ```bash
   git clone https://github.com/cris-nau/cajas-ahorro-grupo06.git
   cd cajas-ahorro-grupo06
   ```

2. Levantar PostgreSQL con Docker:
   ```bash
   docker compose up -d
   ```
   La base usa el **puerto 5433** de la computadora (no el 5432) para no chocar con un PostgreSQL instalado localmente. Los datos de conexión son: base `cajaahorro`, usuario `grupo06`, clave `grupo06`.

3. Ejecutar la aplicación:
   ```bash
   ./mvnw spring-boot:run
   ```
   En Windows: `mvnw.cmd spring-boot:run`. También se puede ejecutar la clase `CajaahorroApplication` desde el IDE.

4. Abrir la documentación de la API:
   ```
   http://localhost:8080/swagger-ui.html
   ```

5. Iniciar sesión: todas las rutas, salvo el login y Swagger, exigen un token JWT.
   - Ejecutar `POST /api/auth/login` con un usuario de prueba, por ejemplo `{"nombreUsuario":"cajero","clave":"Demo2026"}`.
   - Copiar el `token` de la respuesta, pulsar **Authorize** y pegarlo.
   - El token dura 10 minutos y se renueva con `POST /api/auth/renovar` (RNF-SEG-06).

   Usuarios de prueba, que se crean con la base vacía y `app.datos-demo=true`:

   | Usuario | Clave | Perfil | Qué puede hacer |
   |---|---|---|---|
   | `admin` | `Admin2026` | ADMINISTRADOR | Usuarios, perfiles, parámetros, plan de cuentas y tipos de aportación |
   | `cajero` | `Demo2026` | CAJERO | Socios, cuentas, depósitos, retiros, solicitudes de crédito y cobros |
   | `comite` | `Demo2026` | COMITE_CREDITO | Aprueba o rechaza créditos |
   | `contador` | `Demo2026` | CONTADOR | Plan de cuentas, asientos, reversos, cierre diario y Libro Diario |
   | `gerente` | `Demo2026` | GERENCIA | Consultas y reportes |

   Estas claves están publicadas en el repositorio y solo sirven para desarrollo. Con el perfil `prod` la aplicación no arranca con ellas: ver [`docs/seguridad.md`](docs/seguridad.md#producción).

**Si se modifica el DDL**, recrear la base para que se vuelva a cargar:
```bash
docker compose down -v
docker compose up -d
```

## Pruebas y cobertura

Las pruebas usan JUnit 5, Mockito, AssertJ y MockMvc. La cobertura se mide con JaCoCo.

Las pruebas unitarias (`*Test`) no necesitan Docker ni base de datos. En Windows (PowerShell):

```powershell
.\mvnw.cmd clean verify "-Dtest=*Test,!CajaahorroApplicationTests"
```

En Linux o macOS:

```bash
./mvnw clean verify -Dtest='*Test,!CajaahorroApplicationTests'
```

El informe queda en `target/site/jacoco/index.html`. Para exigir el mínimo de 60 % en métodos se agrega el perfil `cobertura`, que hace fallar la compilación si no se cumple:

```powershell
.\mvnw.cmd clean verify -Pcobertura "-Dtest=*Test,!CajaahorroApplicationTests"
```

Las pruebas de integración (`*IT`) usan PostgreSQL real con Testcontainers, así que necesitan Docker en ejecución:

```bash
./mvnw test -Dtest='*IT'
```

**Qué queda fuera de la cobertura unitaria.** Las consultas SQL de los repositorios (`CreditoRepository`, `AsientoRepository`, `ReporteRepository`, etc.), la carga inicial de `DatosIniciales` y el arranque por `main` solo se ejecutan contra la base de datos. En las pruebas unitarias se simulan con Mockito, y las comprueban las pruebas de integración:

| Prueba de integración | Qué comprueba contra PostgreSQL 16 |
|---|---|
| `MovimientoIT`, `ContabilidadIT`, `LibroDiarioIT`, `ConsultaSaldoIT` | Movimientos, asientos, Libro Diario y consulta del socio |
| `CreditosReportesIT` | Flujo completo de crédito y los tres reportes con el rol limitado de producción (`rol_financiero.sql` y `rol_creditos.sql`), incluido que ese rol no pueda borrar créditos |
| `ArranqueIT` | Arranque por `CajaahorroApplication.main` sobre una base vacía: carga inicial completa, clave del administrador cifrada y sin duplicados en un segundo arranque |

**Resultado de la T02.04** (con las ramas de pruebas de los cuatro integrantes fusionadas):

| Métrica | Solo pruebas unitarias | Unitarias e integración |
|---|---|---|
| Métodos | 90,62 % (570 de 629) | 100 % (629 de 629) |
| Líneas | 89,44 % | 98,97 % |
| Ramas | 90,69 % | 95,10 % |

El mínimo de 60 % en métodos se exige sobre las pruebas unitarias, que se ejecutan sin Docker: 610 pruebas. Con las de integración son 638.

| Issue | Responsable | Módulo probado |
|---|---|---|
| #14 | Christian Naula | Base de pruebas, Socios y Cuentas, regla de cobertura |
| #15 | Josué Sáenz | Movimientos y contabilidad |
| #16 | Kevin Mendez | Créditos, reportes y medición |
| #17 | Edwin Angamarca | Usuarios, seguridad y configuración; además, los casos que faltaban en `ConfiguracionCredito`, `AccesoFinanciero` y el cierre diario, las pruebas de integración `CreditosReportesIT` y `ArranqueIT`, y los casos que faltaban en `PlanCuentasService`, `PerfilService` y `TipoAportacionService` |

`lombok.config` marca el código generado por Lombok para que JaCoCo no lo cuente.

**PowerMock:** no se usa porque no es compatible con JUnit 5. Para simular métodos estáticos se usa `mockStatic` de Mockito (ver `CedulaEcuatorianaValidatorTest`).

## Documentación de la API

Todos los servicios se documentan con **Swagger / OpenAPI** y se pueden probar desde `http://localhost:8080/swagger-ui.html` con el botón *Try it out*.

Guías de prueba por módulo: [Configuración y seguridad](docs/guia-pruebas-configuracion.md), [Movimientos y contabilidad](docs/movimientos-contabilidad.md) y [Créditos y reportes](docs/creditos-reportes.md). La matriz de permisos por perfil está en [`docs/seguridad.md`](docs/seguridad.md).

**Consulta de saldo del socio (RF-012).** Es el canal web del socio y no usa los usuarios internos:
1. El cajero emite la credencial del socio con `POST /api/socios/{id}/credencial-consulta`. El token dura 30 días.
2. Con ese token en **Authorize**, el socio consulta `POST /api/consulta/saldo` con su cédula y su número de cuenta, y recibe el saldo y sus 0 a 3 últimos movimientos.

La credencial no sirve para ninguna otra ruta y deja de valer si el socio se inactiva. Se admiten como máximo 10 consultas por minuto por IP.

## Manejo de errores

Todos los errores responden con el mismo formato JSON y mensajes en español, sin trazas técnicas (RNF-USA-04):

```json
{
  "fecha": "2026-12-10T18:30:00",
  "estado": 409,
  "error": "La cédula ya está registrada",
  "campos": { "cedula": "La cédula ya está registrada" }
}
```

| Código | Cuándo ocurre |
|---|---|
| 400 | Datos inválidos, JSON mal formado o parámetro faltante o inválido |
| 401 | Falta el token, no es válido o ya expiró; usuario o clave incorrectos |
| 403 | El perfil no tiene permiso para la acción, o el usuario o perfil está inactivo |
| 404 | El recurso o la ruta no existe |
| 405 | La ruta no admite ese método HTTP |
| 409 | Se incumple una regla de negocio de la SRS, o el dato ya existe |
| 423 | Usuario bloqueado 15 minutos tras 5 intentos fallidos (RNF-SEG-01) |
| 429 | Se superó el límite de consultas de saldo (RNF-SEG-05) |
| 500 | Error interno no controlado |

## Flujo de trabajo con Git

1. Actualizar `main`: `git checkout main` y luego `git pull`.
2. Crear una rama para la tarea: `git checkout -b feature/nombre-tarea`.
3. Hacer commits que referencien la Issue, por ejemplo `git commit -m "Validación de cédula #2"`.
4. Subir la rama: `git push origin feature/nombre-tarea`.
5. Abrir un Pull Request hacia `main` con `Closes #N` en la descripción.
6. Otro integrante revisa y aprueba; luego se hace el merge.

## Uso de Inteligencia Artificial

El uso de herramientas de IA en el código se declara en el Anexo del documento de entrega T02.03, según el numeral 7.6 de las indicaciones: herramienta, prompt, respuesta y revisión crítica.
