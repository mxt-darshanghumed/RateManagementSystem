package com.example.demo.test;

import com.example.demo.entity.BungalowRate;
import com.example.demo.repo.RateRepo;
import com.example.demo.service.RateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.*;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RateServiceTest {

    @InjectMocks
    private RateService rateService;

    @Mock
    private RateRepo rateRepo;

    private BungalowRate sampleRate;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);

        sampleRate = new BungalowRate();
        sampleRate.setId(1);
        sampleRate.setBungalowId(101);
        sampleRate.setNights(3);
        sampleRate.setValue(1000.0);
        sampleRate.setStayDateFrom(LocalDate.of(2025, 01, 01));
        sampleRate.setStayDateTo(LocalDate.of(2025, 12, 31));
        sampleRate.setClosedDate(null);
    }

    // ---------------- Test createRate ----------------
    @Test
    void testCreateRate_NormalSave() {
        when(rateRepo.findEnclosingRate(any(), any(), anyInt())).thenReturn(Optional.empty());
        when(rateRepo.spilttingobject(any(), any(), anyInt())).thenReturn(Optional.empty());
        when(rateRepo.findAdjacentOrMatchingRate(any())).thenReturn(Optional.empty());

        String result = rateService.createRate(sampleRate);

        assertEquals("✅ Rate saved successfully", result);
        verify(rateRepo, times(1)).save(sampleRate);
    }

    // ---------------- Test softDelete ----------------
    @Test
    void testSoftDelete_RecordExists() {
        when(rateRepo.findById(1)).thenReturn(Optional.of(sampleRate));

        String result = rateService.softDelete(1);

        assertEquals("Record Soft Deleted", result);
        assertNotNull(sampleRate.getClosedDate());
        verify(rateRepo, times(1)).save(sampleRate);
    }

    @Test
    void testSoftDelete_RecordDoesNotExist() {
        when(rateRepo.findById(2)).thenReturn(Optional.empty());

        String result = rateService.softDelete(2);
        assertEquals("No such record exists to delete", result);
    }

    // ---------------- Test calculatePrice ----------------
    @Test
    void testCalculatePrice_WithOverlap() {
        when(rateRepo.findByBungalowIdAndClosedDateIsNull(101))
                .thenReturn(Collections.singletonList(sampleRate));

        long totalPrice = rateService.calculatePrice(101,
                LocalDate.of(2025, 11, 10),
                LocalDate.of(2025, 11, 12));

        assertEquals(2000, totalPrice); // 3 nights * 1000
    }

    // ---------------- Test updateRate ----------------
    @Test
    void testUpdateRate_RecordExists() {
        when(rateRepo.findById(1)).thenReturn(Optional.of(sampleRate));
        when(rateRepo.findByClosedDateIsNull()).thenReturn(Collections.singletonList(sampleRate));

        BungalowRate updatedRate = new BungalowRate();
        updatedRate.setId(1);
        updatedRate.setBungalowId(101);
        updatedRate.setNights(5);
        updatedRate.setValue(1200.0);
        updatedRate.setStayDateFrom(LocalDate.of(2025, 11, 10));
        updatedRate.setStayDateTo(LocalDate.of(2025, 11, 14));

        String result = rateService.updateRate(updatedRate);

        assertEquals("✅ Rate updated successfully (with split/merge if applicable)", result);
        verify(rateRepo, atLeastOnce()).save(any(BungalowRate.class));
    }

    @Test
    void testUpdateRate_RecordDoesNotExist() {
        when(rateRepo.findById(2)).thenReturn(Optional.empty());
        when(rateRepo.findEnclosingRate(any(), any(), anyInt())).thenReturn(Optional.empty());
        when(rateRepo.spilttingobject(any(), any(), anyInt())).thenReturn(Optional.empty());
        when(rateRepo.findAdjacentOrMatchingRate(any())).thenReturn(Optional.empty());

        BungalowRate newRate = new BungalowRate();
        newRate.setId(2);
        newRate.setBungalowId(102);
        newRate.setNights(2);
        newRate.setValue(900.0);
        newRate.setStayDateFrom(LocalDate.of(2025, 11, 15));
        newRate.setStayDateTo(LocalDate.of(2025, 11, 16));

        String result = rateService.updateRate(newRate);

        assertEquals("✅ Rate saved successfully", result);
        verify(rateRepo, times(1)).save(newRate);
    }

    // ---------------- Test validateBungalowRate ----------------
    @Test
    void testValidateBungalowRate_InvalidBungalowId() {
        BungalowRate invalid = new BungalowRate();
        invalid.setBungalowId(0);
        invalid.setNights(2);
        invalid.setValue(1000.0);
        invalid.setStayDateFrom(LocalDate.of(2025, 11, 1));
        invalid.setStayDateTo(LocalDate.of(2025, 11, 2));

        String result = rateService.validateBungalowRate(invalid);
        assertEquals("❌ Invalid bungalow ID. It must be a positive integer.", result);
    }

    // ---------------- Test exportRatesToExcel ----------------
    @Test
    void testExportRatesToExcel() throws Exception {
        when(rateRepo.findAll()).thenReturn(Collections.singletonList(sampleRate));

        ByteArrayInputStream result = rateService.exportRatesToExcel();
        assertNotNull(result);
        assertTrue(result.available() > 0);
    }

    // ---------------- Test importRatesFromExcel ----------------
    @Test
    void testImportRatesFromExcel() throws Exception {
        File file = new File("C:\\Users\\d.ghumed\\Downloads\\INPUT1.xlsx");
        assertTrue(file.exists(), "Test Excel file must exist");

        try (FileInputStream fis = new FileInputStream(file)) {
            MockMultipartFile multipartFile = new MockMultipartFile(
                    "file",
                    file.getName(),
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    fis
            );

            assertDoesNotThrow(() -> {
                rateService.importRatesFromExcel(multipartFile);
            });
        }
    }

}
