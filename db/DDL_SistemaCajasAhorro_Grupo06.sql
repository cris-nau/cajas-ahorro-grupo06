-- DDL PostgreSQL - Sistema de Gestión de Cajas de Ahorro (Grupo 06). Generado desde el mismo modelo del DER.
-- Nota: AsientoContable, DetalleAsiento y BitacoraAuditoria son de solo inserción (RNF-DAT-03): revocar UPDATE/DELETE al rol de la aplicación.

CREATE TABLE Perfil (
  id_perfil SERIAL PRIMARY KEY,
  nombre VARCHAR(50) NOT NULL UNIQUE,
  descripcion VARCHAR(200),
  permisos TEXT NOT NULL,
  estado VARCHAR(10) NOT NULL
);

CREATE TABLE Usuario (
  id_usuario SERIAL PRIMARY KEY,
  id_perfil INT NOT NULL,
  nombres VARCHAR(100) NOT NULL,
  cedula CHAR(10) NOT NULL UNIQUE,
  nombre_usuario VARCHAR(30) NOT NULL UNIQUE,
  correo VARCHAR(100) NOT NULL UNIQUE,
  clave_hash VARCHAR(255) NOT NULL,
  estado VARCHAR(10) NOT NULL,
  intentos_fallidos SMALLINT NOT NULL,
  bloqueado_hasta TIMESTAMP,
  fecha_creacion TIMESTAMP NOT NULL
);

CREATE TABLE PlanCuentas (
  id_cuenta_contable SERIAL PRIMARY KEY,
  id_cuenta_padre INT,
  id_cuenta_contrapartida INT,
  codigo VARCHAR(20) NOT NULL UNIQUE,
  nombre VARCHAR(100) NOT NULL,
  nivel SMALLINT NOT NULL,
  naturaleza VARCHAR(10) NOT NULL,
  estado VARCHAR(10) NOT NULL,
  CHECK (naturaleza IN ('ACTIVO','PASIVO','PATRIMONIO','INGRESO','EGRESO'))
);

CREATE TABLE Parametro (
  id_parametro SERIAL PRIMARY KEY,
  id_usuario INT NOT NULL,
  codigo VARCHAR(40) NOT NULL,
  nombre VARCHAR(100) NOT NULL,
  valor DECIMAL(12,4) NOT NULL,
  fecha_vigencia DATE NOT NULL,
  UNIQUE (codigo, fecha_vigencia)
);

CREATE TABLE Socio (
  id_socio SERIAL PRIMARY KEY,
  id_representante INT,
  cedula CHAR(10) NOT NULL UNIQUE,
  nombres VARCHAR(100) NOT NULL,
  apellidos VARCHAR(100) NOT NULL,
  fecha_nacimiento DATE NOT NULL,
  direccion VARCHAR(200) NOT NULL,
  telefono VARCHAR(15) NOT NULL,
  correo VARCHAR(100) NOT NULL,
  estado VARCHAR(10) NOT NULL,
  fecha_registro TIMESTAMP NOT NULL
);

CREATE TABLE Cuenta (
  id_cuenta SERIAL PRIMARY KEY,
  id_socio INT NOT NULL,
  numero_cuenta VARCHAR(20) NOT NULL UNIQUE,
  tipo_cuenta VARCHAR(15) NOT NULL,
  fecha_apertura DATE NOT NULL,
  saldo DECIMAL(12,2) NOT NULL,
  saldo_pignorado DECIMAL(12,2) NOT NULL,
  estado VARCHAR(10) NOT NULL,
  CHECK (tipo_cuenta IN ('AHORRO_VISTA','APORTACION')),
  CHECK (saldo >= 0),
  CHECK (saldo_pignorado >= 0)
);

CREATE TABLE TipoAportacion (
  id_tipo_aportacion SERIAL PRIMARY KEY,
  id_cuenta_contable INT NOT NULL,
  nombre VARCHAR(60) NOT NULL UNIQUE,
  categoria VARCHAR(15) NOT NULL,
  periodicidad VARCHAR(15) NOT NULL,
  monto_minimo DECIMAL(12,2) NOT NULL,
  es_monto_fijo BOOLEAN NOT NULL,
  permite_retiro BOOLEAN NOT NULL,
  estado VARCHAR(10) NOT NULL,
  CHECK (categoria IN ('INGRESO','ORDINARIA','EXTRAORDINARIA')),
  CHECK (monto_minimo >= 0)
);

CREATE TABLE Movimiento (
  id_movimiento BIGSERIAL PRIMARY KEY,
  id_cuenta INT NOT NULL,
  id_usuario INT NOT NULL,
  id_tipo_aportacion INT,
  id_asiento BIGINT NOT NULL UNIQUE,
  numero_comprobante VARCHAR(20) NOT NULL UNIQUE,
  tipo_movimiento VARCHAR(10) NOT NULL,
  fecha_hora TIMESTAMP NOT NULL,
  monto DECIMAL(12,2) NOT NULL,
  saldo_posterior DECIMAL(12,2) NOT NULL,
  concepto VARCHAR(200),
  periodo VARCHAR(7),
  CHECK (tipo_movimiento IN ('DEPOSITO','RETIRO')),
  CHECK (monto > 0)
);

CREATE TABLE AsientoContable (
  id_asiento BIGSERIAL PRIMARY KEY,
  id_usuario INT NOT NULL,
  id_asiento_reversado BIGINT UNIQUE,
  numero_asiento BIGINT NOT NULL UNIQUE,
  fecha_hora TIMESTAMP NOT NULL,
  glosa VARCHAR(200) NOT NULL,
  referencia VARCHAR(50),
  tipo_asiento VARCHAR(15) NOT NULL,
  CHECK (tipo_asiento IN ('AUTOMATICO','ADMINISTRATIVO','REVERSO'))
);

CREATE TABLE DetalleAsiento (
  id_detalle BIGSERIAL PRIMARY KEY,
  id_asiento BIGINT NOT NULL,
  id_cuenta_contable INT NOT NULL,
  linea SMALLINT NOT NULL,
  debe DECIMAL(12,2) NOT NULL,
  haber DECIMAL(12,2) NOT NULL,
  UNIQUE (id_asiento, linea),
  CHECK (debe >= 0),
  CHECK (haber >= 0),
  CHECK ((debe = 0 AND haber > 0) OR (haber = 0 AND debe > 0))
);

CREATE TABLE SolicitudCredito (
  id_solicitud SERIAL PRIMARY KEY,
  id_socio INT NOT NULL,
  id_usuario_registra INT NOT NULL,
  id_usuario_resuelve INT,
  id_socio_garante INT,
  id_cuenta_garantia INT,
  numero_solicitud VARCHAR(20) NOT NULL UNIQUE,
  monto_solicitado DECIMAL(12,2) NOT NULL,
  numero_cuotas SMALLINT NOT NULL,
  frecuencia VARCHAR(15) NOT NULL,
  destino VARCHAR(200) NOT NULL,
  fecha_solicitud TIMESTAMP NOT NULL,
  estado VARCHAR(25) NOT NULL,
  dictamen VARCHAR(500),
  fecha_resolucion TIMESTAMP,
  CHECK (estado IN ('PENDIENTE_EVALUACION','APROBADO','RECHAZADO')),
  CHECK (monto_solicitado > 0),
  CHECK (numero_cuotas > 0)
);

CREATE TABLE Credito (
  id_credito SERIAL PRIMARY KEY,
  id_solicitud INT NOT NULL UNIQUE,
  id_cuenta_desembolso INT,
  id_asiento_desembolso BIGINT UNIQUE,
  numero_credito VARCHAR(20) NOT NULL UNIQUE,
  monto_aprobado DECIMAL(12,2) NOT NULL,
  tasa_interes DECIMAL(7,4) NOT NULL,
  fecha_base DATE NOT NULL,
  modalidad_entrega VARCHAR(15),
  fecha_desembolso DATE,
  saldo_capital DECIMAL(12,2) NOT NULL,
  estado VARCHAR(10) NOT NULL,
  CHECK (estado IN ('APROBADO','VIGENTE','VENCIDO','CANCELADO')),
  CHECK (monto_aprobado > 0),
  CHECK (tasa_interes >= 0)
);

CREATE TABLE CuotaAmortizacion (
  id_cuota BIGSERIAL PRIMARY KEY,
  id_credito INT NOT NULL,
  id_asiento_pago BIGINT,
  numero_cuota SMALLINT NOT NULL,
  fecha_vencimiento DATE NOT NULL,
  capital DECIMAL(12,2) NOT NULL,
  interes DECIMAL(12,2) NOT NULL,
  total_cuota DECIMAL(12,2) NOT NULL,
  saldo_capital DECIMAL(12,2) NOT NULL,
  estado VARCHAR(10) NOT NULL,
  fecha_pago DATE,
  dias_mora SMALLINT NOT NULL,
  valor_mora DECIMAL(12,2) NOT NULL,
  numero_recibo VARCHAR(20),
  UNIQUE (id_credito, numero_cuota),
  CHECK (estado IN ('PENDIENTE','PAGADA','VENCIDA')),
  CHECK (total_cuota = capital + interes)
);

CREATE TABLE BitacoraAuditoria (
  id_bitacora BIGSERIAL PRIMARY KEY,
  id_usuario INT NOT NULL,
  fecha_hora TIMESTAMP NOT NULL,
  modulo VARCHAR(30) NOT NULL,
  accion VARCHAR(50) NOT NULL,
  entidad_afectada VARCHAR(40) NOT NULL,
  id_registro_afectado BIGINT,
  valor_previo TEXT,
  valor_nuevo TEXT
);

-- Claves foráneas
ALTER TABLE Usuario ADD CONSTRAINT fk_usuario_id_perfil FOREIGN KEY (id_perfil) REFERENCES Perfil(id_perfil);
ALTER TABLE BitacoraAuditoria ADD CONSTRAINT fk_bitacoraauditoria_id_usuario FOREIGN KEY (id_usuario) REFERENCES Usuario(id_usuario);
ALTER TABLE Parametro ADD CONSTRAINT fk_parametro_id_usuario FOREIGN KEY (id_usuario) REFERENCES Usuario(id_usuario);
ALTER TABLE Movimiento ADD CONSTRAINT fk_movimiento_id_usuario FOREIGN KEY (id_usuario) REFERENCES Usuario(id_usuario);
ALTER TABLE AsientoContable ADD CONSTRAINT fk_asientocontable_id_usuario FOREIGN KEY (id_usuario) REFERENCES Usuario(id_usuario);
ALTER TABLE SolicitudCredito ADD CONSTRAINT fk_solicitudcredito_id_usuario_registra FOREIGN KEY (id_usuario_registra) REFERENCES Usuario(id_usuario);
ALTER TABLE SolicitudCredito ADD CONSTRAINT fk_solicitudcredito_id_usuario_resuelve FOREIGN KEY (id_usuario_resuelve) REFERENCES Usuario(id_usuario);
ALTER TABLE Socio ADD CONSTRAINT fk_socio_id_representante FOREIGN KEY (id_representante) REFERENCES Socio(id_socio);
ALTER TABLE Cuenta ADD CONSTRAINT fk_cuenta_id_socio FOREIGN KEY (id_socio) REFERENCES Socio(id_socio);
ALTER TABLE SolicitudCredito ADD CONSTRAINT fk_solicitudcredito_id_socio FOREIGN KEY (id_socio) REFERENCES Socio(id_socio);
ALTER TABLE SolicitudCredito ADD CONSTRAINT fk_solicitudcredito_id_socio_garante FOREIGN KEY (id_socio_garante) REFERENCES Socio(id_socio);
ALTER TABLE Movimiento ADD CONSTRAINT fk_movimiento_id_cuenta FOREIGN KEY (id_cuenta) REFERENCES Cuenta(id_cuenta);
ALTER TABLE SolicitudCredito ADD CONSTRAINT fk_solicitudcredito_id_cuenta_garantia FOREIGN KEY (id_cuenta_garantia) REFERENCES Cuenta(id_cuenta);
ALTER TABLE Credito ADD CONSTRAINT fk_credito_id_cuenta_desembolso FOREIGN KEY (id_cuenta_desembolso) REFERENCES Cuenta(id_cuenta);
ALTER TABLE Movimiento ADD CONSTRAINT fk_movimiento_id_tipo_aportacion FOREIGN KEY (id_tipo_aportacion) REFERENCES TipoAportacion(id_tipo_aportacion);
ALTER TABLE TipoAportacion ADD CONSTRAINT fk_tipoaportacion_id_cuenta_contable FOREIGN KEY (id_cuenta_contable) REFERENCES PlanCuentas(id_cuenta_contable);
ALTER TABLE DetalleAsiento ADD CONSTRAINT fk_detalleasiento_id_cuenta_contable FOREIGN KEY (id_cuenta_contable) REFERENCES PlanCuentas(id_cuenta_contable);
ALTER TABLE PlanCuentas ADD CONSTRAINT fk_plancuentas_id_cuenta_padre FOREIGN KEY (id_cuenta_padre) REFERENCES PlanCuentas(id_cuenta_contable);
ALTER TABLE PlanCuentas ADD CONSTRAINT fk_plancuentas_id_cuenta_contrapartida FOREIGN KEY (id_cuenta_contrapartida) REFERENCES PlanCuentas(id_cuenta_contable);
ALTER TABLE Movimiento ADD CONSTRAINT fk_movimiento_id_asiento FOREIGN KEY (id_asiento) REFERENCES AsientoContable(id_asiento);
ALTER TABLE DetalleAsiento ADD CONSTRAINT fk_detalleasiento_id_asiento FOREIGN KEY (id_asiento) REFERENCES AsientoContable(id_asiento);
ALTER TABLE AsientoContable ADD CONSTRAINT fk_asientocontable_id_asiento_reversado FOREIGN KEY (id_asiento_reversado) REFERENCES AsientoContable(id_asiento);
ALTER TABLE Credito ADD CONSTRAINT fk_credito_id_asiento_desembolso FOREIGN KEY (id_asiento_desembolso) REFERENCES AsientoContable(id_asiento);
ALTER TABLE CuotaAmortizacion ADD CONSTRAINT fk_cuotaamortizacion_id_asiento_pago FOREIGN KEY (id_asiento_pago) REFERENCES AsientoContable(id_asiento);
ALTER TABLE Credito ADD CONSTRAINT fk_credito_id_solicitud FOREIGN KEY (id_solicitud) REFERENCES SolicitudCredito(id_solicitud);
ALTER TABLE CuotaAmortizacion ADD CONSTRAINT fk_cuotaamortizacion_id_credito FOREIGN KEY (id_credito) REFERENCES Credito(id_credito);
