package com.retailmanagement.service;

import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.retailmanagement.dto.PurchaseDto;
import com.retailmanagement.dto.SaleDto;
import com.retailmanagement.exception.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/** PDF documents (sales invoice, purchase order). Amounts are plain numbers in the store currency. */
@Service
@RequiredArgsConstructor
public class PdfService {
    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");
    private final SaleService sales;
    private final PurchaseService purchases;
    private final SettingService settings;
    @Value("${app.upload.dir}") private String uploadDir;

    private static final Font H1 = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
    private static final Font B = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
    private static final Font N = FontFactory.getFont(FontFactory.HELVETICA, 9);
    private static final Font HEAD = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE);

    private PdfPCell cell(String t, Font f, int align, boolean border) {
        PdfPCell c = new PdfPCell(new Phrase(t == null ? "" : t, f));
        c.setHorizontalAlignment(align); c.setPadding(4);
        if (!border) c.setBorder(Rectangle.NO_BORDER);
        return c;
    }

    private PdfPCell head(String t, int align) {
        PdfPCell c = new PdfPCell(new Phrase(t, HEAD)); c.setBackgroundColor(new Color(0x3F, 0x51, 0xB5)); c.setHorizontalAlignment(align); c.setPadding(5); return c;
    }

    private void storeHeader(Document doc, Map<String, String> st) throws DocumentException {
        String logo = st.get("store.logo");
        if (logo != null && !logo.isBlank()) {
            try {
                Image img = Image.getInstance(Files.readAllBytes(Path.of(uploadDir).toAbsolutePath().resolve(Path.of(logo).getFileName())));
                img.scaleToFit(70, 70); doc.add(img);
            } catch (Exception ignored) { /* logo is optional */ }
        }
        doc.add(new Paragraph(st.get("store.name"), H1));
        if (!st.get("store.address").isBlank()) doc.add(new Paragraph(st.get("store.address"), N));
        if (!st.get("store.phone").isBlank()) doc.add(new Paragraph("Phone: " + st.get("store.phone"), N));
        if (!st.get("store.gstin").isBlank()) doc.add(new Paragraph("GSTIN: " + st.get("store.gstin"), N));
        doc.add(new Paragraph(" "));
    }

    public byte[] invoicePdf(Long saleId) {
        SaleDto.SaleResponse s = sales.get(saleId);
        Map<String, String> st = settings.all();
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(doc, out);
            doc.open();
            storeHeader(doc, st);
            doc.add(new Paragraph("TAX INVOICE" + (s.status().name().equals("VOIDED") ? "  (VOIDED)" : ""), B));
            doc.add(new Paragraph("Invoice: " + s.invoiceNo() + "    Date: " + s.createdAt().format(DT), N));
            doc.add(new Paragraph("Cashier: " + s.cashierName() + "    Customer: " + s.customerName() + (s.customerPhone() == null ? "" : " (" + s.customerPhone() + ")"), N));
            doc.add(new Paragraph(" "));
            PdfPTable t = new PdfPTable(new float[]{4, 2, 1, 2, 2, 1.5f, 2.2f});
            t.setWidthPercentage(100);
            for (String h : new String[]{"Product", "SKU", "Qty", "Unit price", "Discount", "Tax %", "Line total"}) t.addCell(head(h, h.equals("Product") || h.equals("SKU") ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT));
            for (SaleDto.ItemResponse i : s.items()) {
                t.addCell(cell(i.productName(), N, Element.ALIGN_LEFT, true)); t.addCell(cell(i.sku(), N, Element.ALIGN_LEFT, true));
                t.addCell(cell(String.valueOf(i.quantity()), N, Element.ALIGN_RIGHT, true)); t.addCell(cell(i.unitPrice().toPlainString(), N, Element.ALIGN_RIGHT, true));
                t.addCell(cell(i.discountAmount().toPlainString(), N, Element.ALIGN_RIGHT, true)); t.addCell(cell(i.taxPercent().stripTrailingZeros().toPlainString(), N, Element.ALIGN_RIGHT, true));
                t.addCell(cell(i.lineTotal().toPlainString(), N, Element.ALIGN_RIGHT, true));
            }
            doc.add(t);
            doc.add(new Paragraph(" "));
            PdfPTable tot = new PdfPTable(new float[]{3, 1.5f}); tot.setWidthPercentage(45); tot.setHorizontalAlignment(Element.ALIGN_RIGHT);
            String[][] rows = {{"Subtotal", s.subtotal().toPlainString()}, {"Discount", "-" + s.discountTotal().toPlainString()}, {"Tax", s.taxTotal().toPlainString()},
                    {"GRAND TOTAL", s.grandTotal().toPlainString()}, {"Amount paid", s.amountPaid().toPlainString()}, {"Change", s.changeGiven().toPlainString()}};
            for (String[] r : rows) { boolean g = r[0].startsWith("GRAND"); tot.addCell(cell(r[0], g ? B : N, Element.ALIGN_LEFT, false)); tot.addCell(cell(r[1], g ? B : N, Element.ALIGN_RIGHT, false)); }
            doc.add(tot);
            doc.add(new Paragraph(" "));
            StringBuilder pay = new StringBuilder("Payment: ");
            s.payments().forEach(p -> pay.append(p.method()).append(' ').append(p.amount().toPlainString()).append(p.referenceNo() == null ? "" : " (ref " + p.referenceNo() + ")").append("   "));
            doc.add(new Paragraph(pay.toString(), N));
            doc.add(new Paragraph(" "));
            Paragraph thanks = new Paragraph(st.get("store.footer"), B); thanks.setAlignment(Element.ALIGN_CENTER); doc.add(thanks);
            doc.close();
            return out.toByteArray();
        } catch (ApiException e) { throw e; }
        catch (Exception e) { throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "PDF_FAILED", "Could not generate the PDF"); }
    }

    public byte[] purchasePdf(Long id) {
        PurchaseDto.Response p = purchases.get(id);
        Map<String, String> st = settings.all();
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(doc, out);
            doc.open();
            storeHeader(doc, st);
            doc.add(new Paragraph("PURCHASE ORDER " + p.purchaseNo() + "  [" + p.status() + "]", B));
            doc.add(new Paragraph("Supplier: " + p.supplierName() + "    Date: " + p.createdAt().format(DT), N));
            doc.add(new Paragraph(" "));
            PdfPTable t = new PdfPTable(new float[]{4, 2, 1.3f, 1.3f, 2, 1.5f, 2.2f}); t.setWidthPercentage(100);
            for (String h : new String[]{"Product", "SKU", "Ordered", "Received", "Unit price", "Tax %", "Line total"}) t.addCell(head(h, Element.ALIGN_LEFT));
            for (PurchaseDto.ItemResponse i : p.items()) {
                t.addCell(cell(i.productName(), N, Element.ALIGN_LEFT, true)); t.addCell(cell(i.sku(), N, Element.ALIGN_LEFT, true));
                t.addCell(cell(String.valueOf(i.quantityOrdered()), N, Element.ALIGN_RIGHT, true)); t.addCell(cell(String.valueOf(i.quantityReceived()), N, Element.ALIGN_RIGHT, true));
                t.addCell(cell(i.unitPrice().toPlainString(), N, Element.ALIGN_RIGHT, true)); t.addCell(cell(i.taxPercent().stripTrailingZeros().toPlainString(), N, Element.ALIGN_RIGHT, true));
                t.addCell(cell(i.lineTotal().toPlainString(), N, Element.ALIGN_RIGHT, true));
            }
            doc.add(t);
            doc.add(new Paragraph(" "));
            doc.add(new Paragraph("Subtotal: " + p.subtotal() + "   Tax: " + p.taxTotal() + "   Total: " + p.totalAmount() + "   Paid: " + p.amountPaid() + "   Balance: " + p.balance(), B));
            doc.close();
            return out.toByteArray();
        } catch (Exception e) { throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "PDF_FAILED", "Could not generate the PDF"); }
    }
}
