package com.grupo06.cajaahorro.service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDTrueTypeFont;
import org.apache.pdfbox.pdmodel.font.encoding.WinAnsiEncoding;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** Tabla de textos e importes en USD para comprobantes e informes (RNF-INT-03). */
public record TablaExportable(String titulo, String subtitulo, List<String> encabezados,
                             int[] anchos, List<List<?>> filas) {
    private static final Color TINTA = new Color(23, 56, 78);
    private static final Color FONDO = new Color(237, 244, 247);
    private static final int MARGEN = 24;
    private static final int PASO = 12;
    private static final PDRectangle HOJA = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());

    public byte[] pdf() throws IOException {
        try (var documento = new PDDocument();
             var fuente = PDDocument.class.getResourceAsStream("/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf")) {
            // La fuente latina evita procesar ligaduras por celda en diarios de miles de filas.
            PDFont letra = PDTrueTypeFont.load(documento, fuente, WinAnsiEncoding.INSTANCE);
            int fila = 0;
            int inicio = 0;
            do {
                var pagina = new PDPage(HOJA);
                documento.addPage(pagina);
                try (var lienzo = new PDPageContentStream(documento, pagina)) {
                    float inicioTabla = cabecera(lienzo, letra, documento.getNumberOfPages());
                    float y = inicioTabla;
                    while (fila < filas.size()) {
                        var datos = filas.get(fila);
                        List<List<String>> celdas = new ArrayList<>();
                        int alto = 1;
                        for (int i = 0; i < datos.size(); i++) {
                            var partes = ajustar(letra, dato(datos.get(i)), ancho(i) - 8);
                            celdas.add(partes);
                            alto = Math.max(alto, partes.size());
                        }
                        int disponibles = (int) (y - MARGEN - 6) / PASO;
                        if (alto - inicio > disponibles && y < inicioTabla) break;
                        int fin = Math.min(alto, inicio + disponibles);
                        int altura = (fin - inicio) * PASO + 6;
                        if (fila % 2 == 0) banda(lienzo, FONDO, y, altura);
                        lienzo.setNonStrokingColor(TINTA);
                        float x = MARGEN;
                        for (int i = 0; i < celdas.size(); i++) {
                            var partes = celdas.get(i);
                            for (int j = inicio; j < Math.min(fin, partes.size()); j++) {
                                String parte = partes.get(j);
                                float borde = datos.get(i) instanceof BigDecimal
                                        ? x + ancho(i) - 4 - medir(letra, parte) : x + 4;
                                texto(lienzo, letra, 9, borde, y - 12 - PASO * (j - inicio), parte);
                            }
                            x += ancho(i);
                        }
                        y -= altura;
                        inicio = fin == alto ? 0 : fin;
                        if (inicio > 0) break;
                        fila++;
                    }
                }
            } while (fila < filas.size());
            var salida = new ByteArrayOutputStream();
            documento.save(salida);
            return salida.toByteArray();
        }
    }

    private float cabecera(PDPageContentStream lienzo, PDFont letra, int pagina) throws IOException {
        float y = HOJA.getHeight();
        lienzo.setNonStrokingColor(TINTA);
        texto(lienzo, letra, 18, MARGEN, y - 33, titulo);
        texto(lienzo, letra, 10, MARGEN, y - 51, subtitulo);
        texto(lienzo, letra, 9, HOJA.getWidth() - 95, y - 33, "Página " + pagina);
        banda(lienzo, TINTA, y - 65, 24);
        lienzo.setNonStrokingColor(Color.WHITE);
        float x = MARGEN;
        for (int i = 0; i < encabezados.size(); i++) {
            texto(lienzo, letra, 9, x + 4, y - 80, encabezados.get(i));
            x += ancho(i);
        }
        return y - 89;
    }

    private static void banda(PDPageContentStream lienzo, Color color, float y, int alto) throws IOException {
        lienzo.setNonStrokingColor(color);
        lienzo.addRect(MARGEN, y - alto, HOJA.getWidth() - 2 * MARGEN, alto);
        lienzo.fill();
    }

    private static void texto(PDPageContentStream lienzo, PDFont letra, int puntos,
                              float x, float y, String texto) throws IOException {
        lienzo.beginText();
        lienzo.setFont(letra, puntos);
        lienzo.newLineAtOffset(x, y);
        lienzo.showText(texto);
        lienzo.endText();
    }

    private float ancho(int columna) {
        return (HOJA.getWidth() - 2 * MARGEN) * anchos[columna] / 100;
    }

    private static float medir(PDFont letra, String texto) throws IOException {
        return letra.getStringWidth(texto) * 9 / 1000;
    }

    private static List<String> ajustar(PDFont letra, String valor, float ancho) throws IOException {
        List<String> lineas = new ArrayList<>();
        var actual = new StringBuilder();
        float usado = 0;
        for (int i = 0; i < valor.length();) {
            int codigo = valor.codePointAt(i);
            i += Character.charCount(codigo);
            String simbolo = Character.isISOControl(codigo) ? " " : Character.toString(codigo);
            float anchoSimbolo;
            try {
                anchoSimbolo = medir(letra, simbolo);
            } catch (IllegalArgumentException sinGlifo) {
                simbolo = String.format("U+%04X", codigo);
                anchoSimbolo = medir(letra, simbolo);
            }
            if (usado + anchoSimbolo > ancho) {
                int corte = actual.lastIndexOf(" ") + 1;
                if (corte == 0) corte = actual.length();
                lineas.add(actual.substring(0, corte));
                actual.delete(0, corte);
                usado = medir(letra, actual.toString());
            }
            actual.append(simbolo);
            usado += anchoSimbolo;
        }
        lineas.add(actual.toString());
        return lineas;
    }

    private static String dato(Object valor) {
        return valor instanceof BigDecimal monto ? monto.toPlainString() : valor.toString();
    }

    public byte[] xlsx() throws IOException {
        try (var libro = new XSSFWorkbook()) {
            var hoja = libro.createSheet(titulo);
            var encabezado = libro.createCellStyle();
            var letra = libro.createFont();
            letra.setBold(true);
            letra.setColor(IndexedColors.WHITE.getIndex());
            encabezado.setFont(letra);
            encabezado.setFillForegroundColor(IndexedColors.DARK_TEAL.getIndex());
            encabezado.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            var moneda = libro.createCellStyle();
            moneda.setDataFormat(libro.createDataFormat().getFormat("#,##0.00"));
            var texto = libro.createCellStyle();
            texto.setWrapText(true);
            hoja.createRow(0).createCell(0).setCellValue(titulo);
            hoja.createRow(1).createCell(0).setCellValue(subtitulo);
            var cabecera = hoja.createRow(2);
            for (int i = 0; i < encabezados.size(); i++) {
                hoja.setColumnWidth(i, 256 * Math.min(100, 2 * anchos[i] + 5));
                var celda = cabecera.createCell(i);
                celda.setCellStyle(encabezado);
                celda.setCellValue(encabezados.get(i));
            }
            hoja.createFreezePane(0, 3);
            for (var datos : filas) {
                var fila = hoja.createRow(hoja.getLastRowNum() + 1);
                for (int i = 0; i < datos.size(); i++) {
                    Object valor = datos.get(i);
                    // Excel solo conserva 15 dígitos significativos en celdas numéricas.
                    if (valor instanceof BigDecimal monto && monto.precision() <= 15) {
                        var celda = fila.createCell(i, CellType.NUMERIC);
                        celda.setCellStyle(moneda);
                        celda.getCTCell().setV(monto.toPlainString());
                    } else {
                        var celda = fila.createCell(i, CellType.STRING);
                        celda.setCellStyle(texto);
                        celda.setCellValue(dato(valor));
                    }
                }
            }
            var salida = new ByteArrayOutputStream();
            libro.write(salida);
            return salida.toByteArray();
        }
    }
}
