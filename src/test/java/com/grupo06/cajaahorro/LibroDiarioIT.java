package com.grupo06.cajaahorro;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;

import com.grupo06.cajaahorro.dto.LibroDiarioResponse;
import com.grupo06.cajaahorro.dto.LibroDiarioResponse.Linea;
import com.grupo06.cajaahorro.service.AccionFinanciera;
import com.grupo06.cajaahorro.service.SeguridadFinanciera.Identidad;

import tools.jackson.databind.ObjectMapper;

class LibroDiarioIT extends BaseFinancieraIT {

    private static final String RUTA = "/api/reportes/libro-diario";
    private static final String MES = RUTA + "?desde=2026-12-01&hasta=2026-12-31";
    @Autowired private ObjectMapper json;

    @BeforeEach
    void diario() {
        prepararDatos();
        autorizarTodo();
        admin.execute("""
                INSERT INTO asientocontable(id_asiento,id_usuario,numero_asiento,fecha_hora,glosa,tipo_asiento)
                VALUES (1,1,10,'2026-12-31 23:59:59.999999','Gasto de prueba','ADMINISTRATIVO'),
                       (2,1,11,'2026-12-01 00:00','Depósito de prueba','AUTOMATICO'),
                       (3,1,12,'2027-01-01 00:00','Fuera del rango','ADMINISTRATIVO');
                INSERT INTO detalleasiento(id_asiento,id_cuenta_contable,linea,debe,haber)
                VALUES (1,1,2,0,5.21), (1,3,1,5.21,0),
                       (2,1,1,12.34,0), (2,2,2,0,12.34),
                       (3,1,1,100,0), (3,3,2,0,100);
                INSERT INTO movimiento(id_cuenta,id_usuario,id_asiento,numero_comprobante,
                                       tipo_movimiento,fecha_hora,monto,saldo_posterior)
                VALUES (1,1,2,'PRUEBA-11','DEPOSITO','2026-12-01 00:00',12.34,512.34);
                UPDATE cuenta SET saldo = 512.34 WHERE id_cuenta = 1;
                """);
    }

    @Test
    void incluyeAmbosExtremosYConservaOrdenYTotalesEnTresFormatos() throws Exception {
        byte[] original = descargar(MES, "application/json");
        var diario = json.readValue(original, LibroDiarioResponse.class);
        assertThat(diario.lineas()).extracting(Linea::numeroAsiento).containsExactly(11L, 11L, 10L, 10L);
        assertThat(diario.lineas()).extracting(Linea::codigo).containsExactly("T1", "T2", "T3", "T1");
        assertThat(diario.totalDebe()).isEqualByComparingTo("17.55");
        assertThat(diario.totalHaber()).isEqualByComparingTo("17.55");

        byte[] pdf = descargar(MES + "&formato=PDF", "application/pdf");
        try (var documento = Loader.loadPDF(pdf)) {
            String texto = new PDFTextStripper().getText(documento);
            assertThat(texto).containsSubsequence("Depósito de prueba", "Gasto de prueba", "Totales", "17.55", "17.55")
                    .doesNotContain("Fuera del rango");
        }
        byte[] xlsx = descargar(MES + "&formato=XLSX",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        try (var libro = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            var hoja = libro.getSheetAt(0);
            assertThat(hoja.getLastRowNum()).isEqualTo(7);
            assertThat(hoja.getRow(3).getCell(3).getStringCellValue()).isEqualTo("Depósito de prueba");
            assertThat(hoja.getRow(6).getCell(3).getStringCellValue()).isEqualTo("Gasto de prueba");
            assertThat(hoja.getRow(7).getCell(6).getRawValue()).isEqualTo(diario.totalDebe().toPlainString());
            assertThat(hoja.getRow(7).getCell(7).getRawValue()).isEqualTo(diario.totalHaber().toPlainString());
        }
        var ruta = Files.createDirectories(Path.of("target", "evidencia"));
        Files.write(ruta.resolve("libro-diario.json"), original);
        Files.write(ruta.resolve("libro-diario.pdf"), pdf);
        Files.write(ruta.resolve("libro-diario.xlsx"), xlsx);
    }

    @Test
    void filtraPorMovimientoAsientoYCuenta() throws Exception {
        var deposito = consultar("&tipo=DEPOSITO&idCuentaContable=1");
        assertThat(deposito.lineas()).extracting(Linea::nombre).containsExactly("Cuenta 1");
        assertThat(deposito.totalDebe()).isEqualByComparingTo("12.34");
        assertThat(deposito.totalHaber()).isZero();
        assertThat(consultar("&tipo=AUTOMATICO").lineas()).hasSize(2);
        assertThat(consultar("&tipo=ADMINISTRATIVO").totalHaber()).isEqualByComparingTo("5.21");
        assertThat(consultar("&tipo=RETIRO").lineas()).isEmpty();
    }

    @Test
    @EnabledIfSystemProperty(named = "medir", matches = "true")
    void mideMesConDiezMilLineasPorHttp() throws Exception {
        admin.execute("""
                INSERT INTO asientocontable(id_asiento,id_usuario,numero_asiento,fecha_hora,glosa,tipo_asiento)
                SELECT i, 1, i, TIMESTAMP '2026-11-01' + i * INTERVAL '1 minute',
                       'Asiento mensual de prueba ' || i, 'ADMINISTRATIVO'
                  FROM generate_series(101,5100) i;
                INSERT INTO detalleasiento(id_asiento,id_cuenta_contable,linea,debe,haber)
                SELECT i, 1, 1, 45.67, 0 FROM generate_series(101,5100) i
                UNION ALL
                SELECT i, 2, 2, 0, 45.67 FROM generate_series(101,5100) i;
                """);
        var registro = new StringBuilder("formato,lineas,tiempo_ms,bytes\n");
        for (var formato : List.of("JSON", "PDF", "XLSX")) {
            long inicio = System.nanoTime();
            var respuesta = get(RUTA + "?desde=2026-11-01&hasta=2026-11-30&formato=" + formato);
            long ms = Duration.ofNanos(System.nanoTime() - inicio).toMillis();
            assertThat(respuesta.statusCode()).isEqualTo(200);
            if (formato.equals("JSON")) {
                var diario = json.readValue(respuesta.body(), LibroDiarioResponse.class);
                assertThat(diario.lineas()).hasSize(10000);
                assertThat(diario.totalDebe()).isEqualByComparingTo("228350.00");
                assertThat(diario.totalHaber()).isEqualByComparingTo("228350.00");
            }
            registro.append(formato).append(",10000,").append(ms).append(',')
                    .append(respuesta.body().length).append('\n');
        }
        var ruta = Files.createDirectories(Path.of("target", "evidencia"));
        Files.writeString(ruta.resolve("tiempos-libro-diario.csv"), registro);
    }

    @Test
    void validaFiltrosYExigePermisoDeExportacion() throws Exception {
        assertThat(get(RUTA).statusCode()).isEqualTo(400);
        assertThat(get(MES + "&idCuentaContable=0").statusCode()).isEqualTo(400);
        assertThat(get(MES + "&tipo=DESCONOCIDO").statusCode()).isEqualTo(400);
        assertThat(get(MES.replace("2026-12-31", "2026-11-30")).statusCode()).isEqualTo(409);
        when(seguridad.actual()).thenReturn(Optional.empty());
        assertThat(get(MES).statusCode()).isEqualTo(401);
        when(seguridad.actual()).thenReturn(Optional.of(new Identidad(
                1, null, null, Set.of(AccionFinanciera.CONSULTAR_DIARIO))));
        assertThat(get(MES).statusCode()).isEqualTo(200);
        assertThat(get(MES + "&formato=PDF").statusCode()).isEqualTo(403);
        assertThat(get(MES + "&formato=XLSX").statusCode()).isEqualTo(403);
    }

    private LibroDiarioResponse consultar(String filtros) throws Exception {
        return json.readValue(descargar(MES + filtros, "application/json"), LibroDiarioResponse.class);
    }

    private byte[] descargar(String ruta, String contenido) throws Exception {
        var respuesta = get(ruta);
        assertThat(respuesta.statusCode()).isEqualTo(200);
        assertThat(respuesta.headers().firstValue("Content-Type").orElseThrow()).startsWith(contenido);
        assertThat(respuesta.headers().firstValue("Cache-Control")).contains("no-store");
        return respuesta.body();
    }
}
