package com.grupo06.cajaahorro.config;

import java.math.BigDecimal;
import java.util.List;

import com.grupo06.cajaahorro.model.CategoriaAportacion;
import com.grupo06.cajaahorro.model.CodigoParametro;
import com.grupo06.cajaahorro.model.Naturaleza;
import com.grupo06.cajaahorro.model.Periodicidad;

/**
 * Datos de ejemplo para desarrollo y pruebas desde Swagger (app.datos-demo=true).
 * Los códigos siguen el Catálogo Único de Cuentas de la SEPS; los valores de los parámetros
 * son ilustrativos y la caja debe reemplazarlos por los aprobados en su reglamento.
 */
public final class DatosDemo {

    /** codigoPadre null = cuenta de grupo; contrapartida = código de la cuenta del otro lado del asiento. */
    public record Cuenta(String codigo, String nombre, Naturaleza naturaleza, String codigoPadre, String contrapartida) {}

    public record Valor(CodigoParametro codigo, BigDecimal valor) {}

    public record Tipo(String nombre, CategoriaAportacion categoria, Periodicidad periodicidad, BigDecimal monto,
                       boolean fijo, boolean permiteRetiro, String codigoCuenta) {}

    /** Ordenado de padres a hijas para poder crearlo en una sola pasada. */
    public static final List<Cuenta> PLAN_CUENTAS = List.of(
            new Cuenta("1", "Activo", Naturaleza.ACTIVO, null, null),
            new Cuenta("11", "Fondos disponibles", Naturaleza.ACTIVO, "1", null),
            new Cuenta("1101", "Caja", Naturaleza.ACTIVO, "11", null),
            new Cuenta("1103", "Bancos y otras instituciones financieras", Naturaleza.ACTIVO, "11", null),
            new Cuenta("14", "Cartera de créditos", Naturaleza.ACTIVO, "1", null),
            new Cuenta("1402", "Cartera de créditos de consumo por vencer", Naturaleza.ACTIVO, "14", "1101"),
            new Cuenta("2", "Pasivo", Naturaleza.PASIVO, null, null),
            new Cuenta("21", "Obligaciones con el público", Naturaleza.PASIVO, "2", null),
            new Cuenta("2101", "Depósitos a la vista", Naturaleza.PASIVO, "21", "1101"),
            new Cuenta("3", "Patrimonio", Naturaleza.PATRIMONIO, null, null),
            new Cuenta("31", "Capital social", Naturaleza.PATRIMONIO, "3", null),
            new Cuenta("3103", "Aportes de socios", Naturaleza.PATRIMONIO, "31", "1101"),
            new Cuenta("4", "Gastos", Naturaleza.EGRESO, null, null),
            new Cuenta("41", "Intereses causados", Naturaleza.EGRESO, "4", null),
            new Cuenta("4101", "Intereses por obligaciones con el público", Naturaleza.EGRESO, "41", "1101"),
            new Cuenta("5", "Ingresos", Naturaleza.INGRESO, null, null),
            new Cuenta("51", "Intereses y descuentos ganados", Naturaleza.INGRESO, "5", null),
            new Cuenta("5104", "Intereses de cartera de créditos", Naturaleza.INGRESO, "51", "1101"),
            new Cuenta("56", "Otros ingresos", Naturaleza.INGRESO, "5", null),
            new Cuenta("5690", "Otros ingresos (cuotas de ingreso)", Naturaleza.INGRESO, "56", "1101"));

    public static final List<Valor> PARAMETROS = List.of(
            new Valor(CodigoParametro.TASA_ACTIVA, new BigDecimal("15.0000")),
            new Valor(CodigoParametro.TASA_PASIVA, new BigDecimal("3.0000")),
            new Valor(CodigoParametro.TASA_MORA, new BigDecimal("3.0000")),
            new Valor(CodigoParametro.MONTO_MINIMO_APERTURA_AHORRO, new BigDecimal("10.00")),
            new Valor(CodigoParametro.MONTO_MAXIMO_CREDITO, new BigDecimal("5000.00")),
            new Valor(CodigoParametro.PLAZO_MAXIMO_CREDITO, new BigDecimal("36")),
            new Valor(CodigoParametro.LIMITE_DIARIO_RETIRO, new BigDecimal("500.00")));

    public static final List<Tipo> TIPOS_APORTACION = List.of(
            new Tipo("Cuota de ingreso", CategoriaAportacion.INGRESO, Periodicidad.UNICA,
                    new BigDecimal("20.00"), true, false, "5690"),
            new Tipo("Aportación ordinaria mensual", CategoriaAportacion.ORDINARIA, Periodicidad.MENSUAL,
                    new BigDecimal("10.00"), true, false, "3103"),
            new Tipo("Aportación extraordinaria", CategoriaAportacion.EXTRAORDINARIA, Periodicidad.EVENTUAL,
                    new BigDecimal("5.00"), false, false, "3103"));

    private DatosDemo() {
    }
}
