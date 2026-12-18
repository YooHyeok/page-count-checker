package com.yoohyeok.pagecheck.report;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * 검증 엑셀. 원본 페이지수(E열)만 사람이 적고 나머지 집계는 모두 수식이라 적는 즉시 바뀐다.
 * 원본 페이지수가 비었거나 변환 쪽수가 없는 줄은 일치·불일치 어느 쪽에도 세지 않는다.
 */
public final class PageCountWorkbook {

    private static final String SUMMARY = "요약";
    private static final int FIRST_DATA_ROW = 3;
    private static final Map<String, String> TYPE_NAMES = Map.of(
            "hwp", "한글", "hwpx", "한글",
            "doc", "워드", "docx", "워드",
            "xls", "엑셀", "xlsx", "엑셀",
            "ppt", "파워포인트", "pptx", "파워포인트");

    private final XSSFWorkbook workbook = new XSSFWorkbook();
    private final CellStyle header = style(IndexedColors.GREY_25_PERCENT, true, "General");
    private final CellStyle plain = style(null, false, "General");
    private final CellStyle input = style(IndexedColors.LIGHT_YELLOW, false, "General");
    private final CellStyle percent = style(null, false, "0.0%");
    private final CellStyle decimal = style(null, false, "0.00");

    private PageCountWorkbook() {
    }

    public static void write(Path file, Map<String, List<PageCountRow>> rowsByExtension) throws IOException {
        PageCountWorkbook report = new PageCountWorkbook();
        try (XSSFWorkbook workbook = report.workbook) {
            Sheet summary = workbook.createSheet(SUMMARY);
            rowsByExtension.forEach(report::addExtensionSheet);
            // 원본이 PDF 면 변환한 것이 아니라 일치율 집계에서 뺀다
            report.fillSummary(summary, rowsByExtension.keySet().stream().filter(e -> !e.equals("pdf")).toList());
            // 미리보기처럼 다시 계산하지 않는 프로그램에서도 값이 보이게 결과를 함께 저장한다
            workbook.getCreationHelper().createFormulaEvaluator().evaluateAll();
            workbook.setForceFormulaRecalculation(true);
            Files.createDirectories(file.getParent());
            try (OutputStream out = Files.newOutputStream(file)) {
                workbook.write(out);
            }
        }
    }

    private void addExtensionSheet(String extension, List<PageCountRow> rows) {
        Sheet sheet = workbook.createSheet(extension);
        int last = FIRST_DATA_ROW + rows.size() - 1;
        fillTotals(sheet.createRow(0), last);
        fillHeader(sheet.createRow(1), "구분", "순번", "근거문서", "PDF 변환 페이지수", "원본 페이지수", "오차 페이지수", "비고");
        for (int i = 0; i < rows.size(); i++) {
            PageCountRow source = rows.get(i);
            Row row = sheet.createRow(FIRST_DATA_ROW - 1 + i);
            cell(row, 0, plain).setCellValue(extension);
            cell(row, 1, plain).setCellValue(i + 1);
            cell(row, 2, plain).setCellValue(source.title());
            Cell pages = cell(row, 3, plain);
            if (source.pages() != null) {
                pages.setCellValue(source.pages());
            }
            cell(row, 4, input);
            int excelRow = FIRST_DATA_ROW + i;
            cell(row, 5, plain).setCellFormula("IF(AND(ISNUMBER(D" + excelRow + "),ISNUMBER(E" + excelRow
                    + ")),ABS(D" + excelRow + "-E" + excelRow + "),\"\")");
            cell(row, 6, plain).setCellValue(source.note());
        }
        setWidths(sheet, 12, 10, 60, 20, 16, 16, 40, 10, 12, 10, 20, 10);
        sheet.createFreezePane(0, 2);
        sheet.setAutoFilter(new CellRangeAddress(1, last - 1, 0, 6));
    }

    /** 1행: 이름·값이 번갈아 놓인다. 요약 시트가 D1·F1·L1 을 참조한다 */
    private void fillTotals(Row row, int last) {
        String errors = "F" + FIRST_DATA_ROW + ":F" + last;
        total(row, 0, "총 파일 수", "COUNTA(C" + FIRST_DATA_ROW + ":C" + last + ")", plain);
        total(row, 2, "일치 수", "COUNTIF(" + errors + ",0)", plain);
        total(row, 4, "불일치 수", "COUNTIF(" + errors + ",\">0\")", plain);
        total(row, 6, "일치율", rate("D1", "D1", "F1"), percent);
        total(row, 8, "불일치율", rate("F1", "D1", "F1"), percent);
        total(row, 10, "평균 오차 페이지수", "IF(F1=0,0,SUM(" + errors + ")/F1)", decimal);
    }
    private void fillSummary(Sheet sheet, List<String> extensions) {
        fillHeader(sheet.createRow(0), "순번", "구분", "항목", "일치수", "불일치수", "일치율", "불일치율", "평균오차페이지수");
        for (int i = 0; i < extensions.size(); i++) {
            String extension = extensions.get(i);
            String reference = "'" + extension + "'!";
            int excelRow = i + 2;
            Row row = sheet.createRow(i + 1);
            cell(row, 0, plain).setCellValue(i + 1);
            cell(row, 1, plain).setCellValue(extension);
            cell(row, 2, plain).setCellValue(TYPE_NAMES.getOrDefault(extension, "기타"));
            cell(row, 3, plain).setCellFormula(reference + "D1");
            cell(row, 4, plain).setCellFormula(reference + "F1");
            fillRates(row, excelRow);
            cell(row, 7, decimal).setCellFormula(reference + "L1");
        }
        setWidths(sheet, 8, 14, 16, 12, 12, 12, 12, 20);
        sheet.createFreezePane(0, 1);
        if (extensions.isEmpty()) {
            return;
        }
        int last = extensions.size() + 1;
        Row total = sheet.createRow(last);
        cell(total, 0, header);
        cell(total, 1, header).setCellValue("합계");
        cell(total, 2, header);
        cell(total, 3, plain).setCellFormula("SUM(D2:D" + last + ")");
        cell(total, 4, plain).setCellFormula("SUM(E2:E" + last + ")");
        fillRates(total, last + 1);
        // 확장자별 평균을 다시 평균 내지 않고 불일치 건수로 가중한다
        cell(total, 7, decimal).setCellFormula("IF(E" + (last + 1) + "=0,0,SUMPRODUCT(E2:E" + last + ",H2:H" + last
                + ")/E" + (last + 1) + ")");
    }

    private void fillRates(Row row, int excelRow) {
        String matched = "D" + excelRow;
        String mismatched = "E" + excelRow;
        cell(row, 5, percent).setCellFormula(rate(matched, matched, mismatched));
        cell(row, 6, percent).setCellFormula(rate(mismatched, matched, mismatched));
    }

    private static String rate(String part, String matched, String mismatched) {
        return "IF(" + matched + "+" + mismatched + "=0,\"\"," + part + "/(" + matched + "+" + mismatched + "))";
    }

    private void total(Row row, int column, String name, String formula, CellStyle valueStyle) {
        cell(row, column, header).setCellValue(name);
        cell(row, column + 1, valueStyle).setCellFormula(formula);
    }

    private void fillHeader(Row row, String... names) {
        for (int c = 0; c < names.length; c++) {
            cell(row, c, header).setCellValue(names[c]);
        }
    }

    private static Cell cell(Row row, int column, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellStyle(style);
        return cell;
    }

    private static void setWidths(Sheet sheet, int... characters) {
        for (int c = 0; c < characters.length; c++) {
            sheet.setColumnWidth(c, characters[c] * 256);
        }
    }

    private CellStyle style(IndexedColors fill, boolean bold, String format) {
        CellStyle style = workbook.createCellStyle();
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        style.setDataFormat(workbook.createDataFormat().getFormat(format));
        if (fill != null) {
            style.setFillForegroundColor(fill.getIndex());
            style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }
        if (bold) {
            Font font = workbook.createFont();
            font.setBold(true);
            style.setFont(font);
        }
        return style;
    }
}
