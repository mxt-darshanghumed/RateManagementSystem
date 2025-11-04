package com.example.demo.controller;

import com.example.demo.DTO.PriceRequest;
import com.example.demo.entity.BungalowRate;
import com.example.demo.service.RateService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

/**
 * 🌴 {@code RateController} - REST Controller for managing bungalow rates.
 *
 * <p>This controller provides endpoints for:
 * <ul>
 *     <li> Creating, updating, and retrieving bungalow rates</li>
 *     <li>️ Handling automatic splitting and merging of overlapping rate periods</li>
 *     <li> Importing and exporting rate data via Excel files</li>
 *     <li> Calculating stay prices based on bungalow rates</li>
 *     <li>️ Supporting both soft deletes (close record) and hard deletes (permanent removal)</li>
 * </ul>
 *
 * <p>All business logic related to merging, splitting, overlapping, and persistence
 * is handled by {@link RateService}.
 *
 * <p>Base Path: {@code /api}
 *
 * @author
 * @version 1.0
 */
@RestController
@RequestMapping("/api")
public class RateController {

    @Autowired
    private RateService rateService;

    /**
     * Creates a new Bungalow Rate.
     *
     * <p>This endpoint automatically determines whether the new rate should:
     * <ul>
     *     <li>🔹 Be <b>split</b> if it falls inside an existing rate period</li>
     *     <li>🔹 Be <b>merged</b> if it continues or adjoins an existing rate</li>
     *     <li>🔹 Be <b>saved normally</b> if no overlap or merge is needed</li>
     * </ul>
     *
     * The method checks for overlapping and merging scenarios before saving the rate.
     * If overlapping is detected, the new rate is not saved.
     *
     * @param newRate The {@link BungalowRate} object to be created.
     * @return A string indicating the result ("done" or "Overlapping avoided").
     */
    @PostMapping()
    public String createRate(@RequestBody BungalowRate newRate) {
        // Step 1: Validate input
      return rateService.createRate(newRate);
    }

    /**
     * Retrieves all bungalow rates from the database.
     *
     * <p>If no records are found, a message saying <b>"No rates in Database"</b> is returned.
     *
     * @return A list of {@link BungalowRate} objects or a message if no records exist.
     */
    @RequestMapping("/getAllRates")
    public Object getAllRates() {
        List<BungalowRate> list = rateService.getAllRates();
        if (!list.isEmpty()) {
            return list;
        } else {
            return "No rates in Database";
        }
    }

//    /**
//     * Updates an existing bungalow rate.
//     *
//     * <p>The method resets the record ID and closed date to treat the update as a new entry.
//     * It then reuses the same business logic from {@link #createRate(BungalowRate)} to ensure
//     * consistency in handling merge/split/overlap scenarios.
//     *
//     * @param newRate The updated {@link BungalowRate} object.
//     * @return A string confirmation message ("updated").
//     */


//    @PutMapping
//    public String update(@RequestBody BungalowRate newRate) {
//        newRate.setId(null);
//        newRate.setClosedDate(null);
//        //rateService.createRate(newRate);
//        rateService.mergeAndSaveRates(newRate);
//        return "updated";
//    }

    @PutMapping
    public String update(@RequestBody BungalowRate newRate) {
        return rateService.updateRate(newRate);
    }



    /**
     * Retrieves a specific bungalow rate by its ID.
     *
     * <p>If the rate exists, it returns the full record details; otherwise, it returns
     * a message indicating that the rate was not found.
     *
     * @param id The ID of the bungalow rate.
     * @return The {@link BungalowRate} object if found, or a message "No such Rate".
     */
    @RequestMapping("/getratebyid/{id}")
    public Object getRateById(@PathVariable Integer id) {
        Optional<BungalowRate> object1 = rateService.getById(id);
        if (object1.isPresent()) {
            System.out.println(object1.get().getClosedDate());
            return object1;
        } else {
            System.out.println("No such rate here");
            return "No such Rate";
        }
    }

    /**
     * Retrieves all rates associated with a particular bungalow.
     *
     * @param id The bungalow ID.
     * @return A list of {@link BungalowRate} objects for the given bungalow,
     *         or a message "No such rate" if none are found.
     */
    @RequestMapping("/getratebybungalowid/{id}")
    public Object getRateByBungalowId(@PathVariable Integer id) {
        List<BungalowRate> object = rateService.getByBungalowId(id);
        if (object.isEmpty()) {
            return "No such rate";
        } else {
            return object;
        }
    }

    /**
     * Permanently deletes a bungalow rate from the database (Hard Delete).
     *
     * <p>After deletion, it also triggers the merging logic to maintain data consistency.
     *
     * @param id The ID of the rate to delete.
     * @return A confirmation message from the {@link RateService#hardDelete(Integer)} method.
     */
    @DeleteMapping("/deleterate/{id}")
    public String deleteRate(@PathVariable Integer id) {
        String s = rateService.hardDelete(id);
        rateService.mergeAndSaveRates(new BungalowRate());
        return s;
    }

    /**
     * Soft deletes a bungalow rate.
     *
     * <p>Instead of removing the record from the database, this sets the <b>closed_date</b>
     * field to mark the rate as inactive.
     *
     * @param id The ID of the rate to be soft deleted.
     * @return A string message confirming the closure of the rate.
     */
    @DeleteMapping("/closerate/{id}")
    public String closeRate(@PathVariable Integer id) {
        return rateService.softDelete(id);
    }

    /**
     * Calculates the total price for a given bungalow stay.
     *
     * <p>This endpoint receives a {@link PriceRequest} object containing:
     * <ul>
     *     <li>Bungalow ID</li>
     *     <li>Stay start date</li>
     *     <li>Stay end date</li>
     * </ul>
     * It calculates the price by fetching applicable rates from the database.
     *
     * @param request A {@link PriceRequest} containing bungalow ID and stay period.
     * @return The total calculated price as a {@code long}.
     */
    @PostMapping("/calculate")
    public Object Price(@RequestBody PriceRequest request) {
        LocalDate stayFrom = LocalDate.parse(request.getStayFrom(), DateTimeFormatter.ISO_DATE);
        LocalDate stayTo = LocalDate.parse(request.getStayTo(), DateTimeFormatter.ISO_DATE);

        Long price= rateService.calculatePrice(request.getBungalowId(), stayFrom, stayTo);
        if(price>0)
        {
            return price;
        }else
        {
            return "No Rates exist for this date range";
        }
    }

    /**
     * Imports bungalow rates from an uploaded Excel file.
     *
     * <p>The Excel file must follow the expected column format for bungalow rates.
     * The method calls {@link RateService#importRatesFromExcel(MultipartFile)} to handle
     * the file parsing and saving.
     *
     * @param file The uploaded Excel file containing bungalow rate data.
     * @return A success or failure message wrapped in a {@link ResponseEntity}.
     */
    @PostMapping("/import")
    public ResponseEntity<String> importRates(@RequestParam("file") MultipartFile file) {
        try {
            rateService.importRatesFromExcel(file);
            return ResponseEntity.ok("✅ Rates imported successfully!");
        } catch (IOException e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body("❌ Error importing rates: " + e.getMessage());
        }
    }

    /**
     * Exports all bungalow rates to an Excel file.
     *
     * <p>The generated Excel file is returned as a downloadable response with the filename
     * <b>"bungalow_rates.xlsx"</b>.
     *
     * @return A {@link ResponseEntity} containing the Excel file as an {@link InputStreamResource}.
     * @throws IOException if an error occurs during file creation.
     */
    @GetMapping("/export")
    public ResponseEntity<InputStreamResource> exportRates() throws IOException {
        ByteArrayInputStream in = rateService.exportRatesToExcel();

        HttpHeaders headers = new HttpHeaders();
        headers.add("Content-Disposition", "attachment; filename=bungalow_rates.xlsx");

        return ResponseEntity.ok()
                .headers(headers)
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(new InputStreamResource(in));
    }
}
