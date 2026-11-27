package com.retailmanagement.service;

import com.retailmanagement.dto.ReportTable;
import com.retailmanagement.exception.ApiException;
import com.retailmanagement.util.CsvUtil;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Service
public class ExportService {
    public byte[] csv(ReportTable t) { return CsvUtil.toCsv(t.columns(), t.rows()).getBytes(StandardCharsets.UTF_8); }

    public byte[] xlsx(ReportTable t) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sh = wb.createSheet(t.title().length() > 30 ? t.title().substring(0, 30).replaceAll("[\\\\/?*\\[\\]:]", "") : t.title().replaceAll("[\\\\/?*\\[\\]:]", ""));
            CellStyle bold = wb.createCellStyle(); Font f = wb.createFont(); f.setBold(true); bold.setFont(f);
            Row h = sh.createRow(0);
            for (int i = 0; i < t.columns().size(); i++) { Cell c = h.createCell(i); c.setCellValue(t.columns().get(i)); c.setCellStyle(bold); }
            int r = 1;
            for (List<Object> row : t.rows()) {
                Row xr = sh.createRow(r++);
                for (int i = 0; i < row.size(); i++) {
                    Object v = row.get(i); Cell c = xr.createCell(i);
                    if (v instanceof Number n) c.setCellValue(n.doubleValue());
                    else {   // text cells: neutralise formula injection
                        String s = v == null ? "" : v.toString();
                        if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0) s = "'" + s;
                        c.setCellValue(s);
                    }
                }
            }
            for (int i = 0; i < t.columns().size(); i++) sh.autoSizeColumn(i);
            wb.write(out);
            return out.toByteArray();
        } catch (Exception e) { throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "EXPORT_FAILED", "Could not build the Excel file"); }
    }
}
