package com.example.demo.service;

import com.example.demo.entity.BungalowRate;
import com.example.demo.repo.RateRepo;
import jakarta.transaction.Transactional;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

import java.util.*;

@Service
public class RateService {

    @Autowired
    private RateRepo rateRepo;

    // ✅ Main createRate() method with new behavior
    @Transactional
    public String createRate(BungalowRate newRate) {
        // Step 1️⃣: Validation
        String validationError = validateBungalowRate(newRate);
        if (validationError != null) {
            return validationError;
        }
        normalizeRate(newRate);

        // Step 2️⃣: Business logic (split, merge, overlap)
        Optional<BungalowRate> OptionalSplittingObject = findRate(newRate);
        Optional<BungalowRate> OptionalSplittingObject2 = findRate2(newRate);
        Optional<BungalowRate> OptionalMergingObject = mergingobject(newRate);

        if (OptionalSplittingObject.isPresent() || OptionalSplittingObject2.isPresent()) {
            System.out.println("Splitting is running");
            if (OptionalSplittingObject.isPresent()) {
                splitting(OptionalSplittingObject.get(), newRate);
            } else {
                splitting(OptionalSplittingObject2.get(), newRate);
            }
        } else if (OptionalMergingObject.isPresent()) {
            System.out.println("Merging is running");
            mergeAndSaveRates(newRate);
        } else {
            System.out.println("Both are empty");
            if (overLapping(newRate)) {
                return "❌ Overlapping avoided";
            } else {
                System.out.println("Normal Save is running");
                save(newRate);
            }
        }

        // Step 3️⃣: If closedDate was provided → soft delete with that date
        if (newRate.getClosedDate() != null) {
            System.out.println("➡️ Performing custom soft delete with closedDate = " + newRate.getClosedDate());
            softDeleteCustom(newRate);
            return "✅ Rate processed (split/merge/normal) and soft-deleted with closedDate " + newRate.getClosedDate();
        }

        // Step 4️⃣: Normal success message
        return "✅ Rate saved successfully";
    }


    /**
     * Fetches all bungalow rates where closed_date is NULL (i.e., active rates).
     *
     * @return List of active {@link BungalowRate} records.
     */
    public List<BungalowRate> getAllRates() {
        return rateRepo.findByClosedDateIsNull();
    }

    /**
     * Retrieves a bungalow rate by its unique ID.
     *
     * @param id Unique identifier of the bungalow rate.
     * @return Optional containing the {@link BungalowRate} if found, otherwise empty.
     */
    public Optional<BungalowRate> getById(Integer id) {
        return rateRepo.findById(id);
    }


    /**
     * Performs a "soft delete" by marking the record as closed (sets closed_date to current date)
     * instead of physically deleting it from the database.
     *
     * @param id ID of the bungalow rate to soft-delete.
     * @return Message indicating success or if no record was found.
     */
    public String softDelete(Integer id) {
        Optional<BungalowRate> rate = rateRepo.findById(id);
        if (rate.isPresent()) {
            rate.get().setClosedDate(LocalDate.now());
            save(rate.get());
            return "Record Soft Deleted";
        } else {
            return "No such record exists to delete";
        }
    }

    // ✅ New custom soft delete using provided closedDate
    public String softDeleteCustom(BungalowRate rate) {
        Optional<BungalowRate> existingRate = rateRepo.findById(rate.getId());
        if (existingRate.isPresent()) {
            BungalowRate existing = existingRate.get();
            existing.setClosedDate(rate.getClosedDate());
            save(existing);
            return "✅ Record soft-deleted with custom closed date: " + rate.getClosedDate();
        } else {
            return "❌ No record found for soft delete";
        }
    }



    /**
     * Performs a "hard delete" — permanently removes the record from the database.
     *
     * @param id ID of the bungalow rate to delete.
     * @return Confirmation message or "Rate Not Found" if absent.
     */
    public String hardDelete(Integer id) {
        Optional<BungalowRate> rate = rateRepo.findById(id);
        System.out.println(rate.isPresent());
        if (rate.isPresent()) {
            rateRepo.delete(rate.get());
            return "Rate Deleted successfully on " + LocalDate.now();
        } else {
            return "Rate Not Found";
        }
    }





    /**
     * Retrieves all active (non-closed) rates for a specific bungalow.
     *
     * @param id Bungalow ID.
     * @return List of active {@link BungalowRate} records for the given bungalow.
     */
    public List<BungalowRate> getByBungalowId(Integer id) {
        return rateRepo.findByBungalowIdAndClosedDateIsNull(id);
    }






    /**
     * Saves a new bungalow rate or updates an existing one.
     *
     * @param object {@link BungalowRate} to be saved.
     * @return Confirmation message after saving.
     */
    public String save(BungalowRate object) {
        rateRepo.save(object);
        return "Rate saved";
    }






    /**
     * Finds an existing bungalow rate that completely encloses the given date range.
     *
     * @param rate {@link BungalowRate} containing stayDateFrom, stayDateTo, and bungalowId.
     * @return Optional containing the matching {@link BungalowRate} if found.
     */
    public Optional<BungalowRate> findRate(BungalowRate rate) {
        return rateRepo.findEnclosingRate(rate.getStayDateFrom(), rate.getStayDateTo(), rate.getBungalowId());
    }

    /**
     * Finds a rate record that might overlap with or be adjacent to the given rate (used in splitting logic).
     *
     * @param rate {@link BungalowRate} to check for overlapping/adjacent record.
     * @return Optional of the overlapping rate if found.
     */
    public Optional<BungalowRate> findRate2(BungalowRate rate) {
        return rateRepo.spilttingobject(rate.getStayDateFrom(), rate.getStayDateTo(), rate.getBungalowId());
    }

    /**
     * Creates one part (first or second half) of an old rate during splitting.
     *
     * @param oldRate Existing rate to be split.
     * @param newRate The new rate defining the split boundaries.
     * @param isFirstHalf True for the part before newRate; false for after newRate.
     * @return New {@link BungalowRate} object representing the selected half.
     */
    public BungalowRate copySplitPart(BungalowRate oldRate, BungalowRate newRate, boolean isFirstHalf) {
        BungalowRate part = new BungalowRate();
        part.setBungalowId(oldRate.getBungalowId());
        part.setNights(oldRate.getNights());
        part.setValue(oldRate.getValue());

        if (isFirstHalf) {
            // "First half" — from old start until the day before newRate starts
            part.setStayDateFrom(oldRate.getStayDateFrom());
            part.setStayDateTo(newRate.getStayDateFrom().minusDays(1));
        } else {
            // "Second half" — from the day after newRate ends until old end
            part.setStayDateFrom(newRate.getStayDateTo().plusDays(1));
            part.setStayDateTo(oldRate.getStayDateTo());
        }

        return part;
    }


    /**
     * Splits an existing rate into two parts when a new rate overlaps within its period.
     * 1. Closes the old rate.
     * 2. Creates first & second halves around the new rate.
     * 3. Saves the new rate and triggers merging if needed.
     *
     * @param oldRate Existing rate that overlaps with newRate.
     * @param newRate New rate being inserted.
     * @return String message "All done" once split and merge operations complete.
     */
    public String splitting(BungalowRate oldRate, BungalowRate newRate) {
        Optional<BungalowRate> optionalSplittingObject2 = findRate2(newRate);

        // If newRate fully matches oldRate and same value, no need to split
        if (((oldRate.getStayDateFrom().isBefore(newRate.getStayDateFrom()) &&
                oldRate.getStayDateTo().isAfter(newRate.getStayDateTo()))
                || (oldRate.getStayDateFrom().isEqual(newRate.getStayDateFrom()) &&
                (oldRate.getStayDateTo().isAfter(newRate.getStayDateTo()) ||
                        oldRate.getStayDateTo().isEqual(newRate.getStayDateTo()))))
                && oldRate.getValue().equals(newRate.getValue())) {
            return "done";
        }

        // ✅ Create first and second parts using the unified method
        BungalowRate firstHalf = copySplitPart(oldRate, newRate, true);
        BungalowRate secondHalf = copySplitPart(oldRate, newRate, false);
        oldRate.setClosedDate(LocalDate.now());

        // Save first half if valid
        if (!firstHalf.getStayDateFrom().equals(newRate.getStayDateFrom())) {
            save(firstHalf);
        }

        // Handle second half & adjacent overlaps
        Optional<BungalowRate> splittingobject2 = rateRepo.SplittingObject2(newRate.getStayDateTo());
        if (!secondHalf.getStayDateFrom().isAfter(oldRate.getStayDateTo()) && splittingobject2.isEmpty()) {
            save(secondHalf);
        } else if (splittingobject2.isPresent()) {
            secondHalf.setStayDateTo(splittingobject2.get().getStayDateTo());
            splittingobject2.get().setClosedDate(LocalDate.now());
            save(splittingobject2.get());
            secondHalf.setValue(splittingobject2.get().getValue());
            save(secondHalf);
        }

        save(oldRate);

        // ✅ Merge with any adjacent rate if applicable
        Optional<BungalowRate> optionalOldRate = rateRepo.findAdjacentOrMatchingRate(newRate);
        if (optionalOldRate.isPresent()) {
           // merging(newRate);
            mergeAndSaveRates(newRate);
        } else {
            save(newRate);
        }

        return "All done";
    }



    //------------------------------------------------------------------------------------------------------------------------



    /**
     * Finds an existing rate that can be merged with the given rate (adjacent or overlapping).
     *
     * @param newRate The rate to merge.
     * @return Optional containing merge candidate if found.
     */
    public Optional<BungalowRate> mergingobject(BungalowRate newRate) {
        return rateRepo.findAdjacentOrMatchingRate(newRate);
    }

    /**
     * Merges overlapping or adjacent bungalow rates into a single continuous record.
     * Handles multiple merge cases:
     * - Adjacent start/end dates
     * - Overlapping ranges
     * - Equal value merges
     *
     * @param newRate New or updated {@link BungalowRate} to merge.
     * @return Message "Everything done" after merge operation completes.
     */
    public String merging(BungalowRate newRate) {
        Optional<BungalowRate> optionalOldRate = rateRepo.findAdjacentOrMatchingRate(newRate);
        if (optionalOldRate.isPresent()) {
            BungalowRate oldRate = optionalOldRate.get();

            // Case 1: Old rate fully encloses new rate
            if (oldRate.getStayDateFrom().isBefore(newRate.getStayDateFrom())
                    && oldRate.getStayDateTo().isAfter(newRate.getStayDateTo())) {
                return "done";
            }

            // Case 2: Rates share start or end date
            if (oldRate.getStayDateFrom().isEqual(newRate.getStayDateFrom())
                    || oldRate.getStayDateTo().isEqual(newRate.getStayDateTo())) {

                if (oldRate.getStayDateTo().isBefore(newRate.getStayDateTo())) {
                    oldRate.setClosedDate(LocalDate.now());
                    save(oldRate);

                    BungalowRate newObject = new BungalowRate();
                    newObject.setStayDateFrom(oldRate.getStayDateFrom());
                    newObject.setStayDateTo(newRate.getStayDateTo());
                    newObject.setClosedDate(null);
                    newObject.setValue(oldRate.getValue());
                    newObject.setNights(oldRate.getNights());
                    newObject.setBungalowId(oldRate.getBungalowId());
                    save(newObject);
                    return "done";
                } else {
                    oldRate.setClosedDate(LocalDate.now());
                    save(oldRate);

                    BungalowRate newObject = new BungalowRate();
                    newObject.setStayDateFrom(newRate.getStayDateFrom());
                    newObject.setStayDateTo(oldRate.getStayDateTo());
                    newObject.setClosedDate(null);
                    newObject.setValue(oldRate.getValue());
                    newObject.setNights(oldRate.getNights());
                    newObject.setBungalowId(oldRate.getBungalowId());
                    save(newObject);
                    return "done";
                }
            }

            // Case 3: Partial overlap before or after
            if (oldRate.getStayDateFrom().isBefore(newRate.getStayDateFrom())) {
                oldRate.setStayDateTo(newRate.getStayDateTo());
                save(oldRate);

                Optional<BungalowRate> object = rateRepo.findByBungalowIdAndStayDateFromAndClosedDateIsNull(
                        newRate.getBungalowId(), newRate.getStayDateFrom());

                if (object.isEmpty()) {
                    return " ";
                }

                BungalowRate b1 = object.get();
                BungalowRate split1 = new BungalowRate();
                split1.setBungalowId(b1.getBungalowId());
                split1.setNights(b1.getNights());
                split1.setValue(b1.getValue());
                split1.setStayDateFrom(b1.getStayDateFrom());
                split1.setStayDateTo(newRate.getStayDateTo());
                split1.setClosedDate(LocalDate.now());
                save(split1);

                b1.setStayDateFrom(newRate.getStayDateTo().plusDays(1));
                save(b1);
            } else {
                BungalowRate b = oldRate;
                b.setStayDateFrom(newRate.getStayDateFrom());
                save(b);

                Optional<BungalowRate> object = rateRepo.findByBungalowIdAndStayDateToAndClosedDateIsNull(
                        newRate.getBungalowId(), newRate.getStayDateTo());
                BungalowRate rate = object.get();

                if (oldRate.getStayDateFrom().minusDays(1).isEqual(newRate.getStayDateTo())) {
                    rate.setClosedDate(LocalDate.now());
                } else {
                    Integer i = rate.getStayDateTo().getDayOfMonth();
                    rate.setStayDateTo(rate.getStayDateTo().minusDays(i));
                }
                save(rate);
            }
        }
        return "Everything done";
    }


    //   public String merging(BungalowRate newRate) { // Optional<BungalowRate> optionalOldRate = rateRepo.findAdjacentOrMatchingRate(newRate); // // if (optionalOldRate.isPresent()) { // BungalowRate oldRate = optionalOldRate.get(); // System.out.println(oldRate+"244"); // // Existing logic for overlapping and equal dates // if (oldRate.getStayDateFrom().isBefore(newRate.getStayDateFrom()) // && oldRate.getStayDateTo().isAfter(newRate.getStayDateTo())) { // return "done"; // } // // if (oldRate.getStayDateFrom().isEqual(newRate.getStayDateFrom()) // || oldRate.getStayDateTo().isEqual(newRate.getStayDateTo())) { // // if (oldRate.getStayDateTo().isBefore(newRate.getStayDateTo())) { // oldRate.setClosedDate(LocalDate.now()); // save(oldRate); // // BungalowRate newObject = new BungalowRate(); // newObject.setStayDateFrom(oldRate.getStayDateFrom()); // newObject.setStayDateTo(newRate.getStayDateTo()); // newObject.setClosedDate(null); // newObject.setValue(oldRate.getValue()); // newObject.setNights(oldRate.getNights()); // newObject.setBungalowId(oldRate.getBungalowId()); // save(newObject); // newRate = newObject; // update newRate for recursive merging // } else { // oldRate.setClosedDate(LocalDate.now()); // save(oldRate); // // BungalowRate newObject = new BungalowRate(); // newObject.setStayDateFrom(newRate.getStayDateFrom()); // newObject.setStayDateTo(oldRate.getStayDateTo()); // newObject.setClosedDate(null); // newObject.setValue(oldRate.getValue()); // newObject.setNights(oldRate.getNights()); // newObject.setBungalowId(oldRate.getBungalowId()); // save(newObject); // newRate = newObject; // update newRate for recursive merging // } // } else if (oldRate.getStayDateFrom().isBefore(newRate.getStayDateFrom())) { // oldRate.setStayDateTo(newRate.getStayDateTo()); // save(oldRate); // // Optional<BungalowRate> object = rateRepo.findByBungalowIdAndStayDateFromAndClosedDateIsNull( // newRate.getBungalowId(), newRate.getStayDateFrom()); // //// if (object.isEmpty()) { //// return " "; //// } // // BungalowRate b1 = object.get(); // BungalowRate split1 = new BungalowRate(); // split1.setBungalowId(b1.getBungalowId()); // split1.setNights(b1.getNights()); // split1.setValue(b1.getValue()); // split1.setStayDateFrom(b1.getStayDateFrom()); // split1.setStayDateTo(newRate.getStayDateTo()); // split1.setClosedDate(LocalDate.now()); // System.out.println(split1+"301"); // save(split1); // // b1.setStayDateFrom(newRate.getStayDateTo().plusDays(1)); // System.out.println(b1+"304"); // save(b1); // } else { // BungalowRate b = oldRate; // b.setStayDateFrom(newRate.getStayDateFrom()); // System.out.println(b+" 310"); // save(b); // // Optional<BungalowRate> object = rateRepo.findByBungalowIdAndStayDateToAndClosedDateIsNull( // newRate.getBungalowId(), newRate.getStayDateTo()); // BungalowRate rate = object.get(); // // if (oldRate.getStayDateFrom().minusDays(1).isEqual(newRate.getStayDateTo())) { // rate.setClosedDate(LocalDate.now()); // } else { // Integer i = rate.getStayDateTo().getDayOfMonth(); // rate.setStayDateTo(rate.getStayDateTo().minusDays(i)); // } // System.out.println(rate+" 319"); // save(rate); // } // // // --- RECURSIVE ADJACENT MERGING FIXED --- // boolean merged; // do { // merged = false; // // find next adjacent row for same bungalow where closedDate is null // List<BungalowRate> adjacentList = rateRepo.findByBungalowIdAndClosedDateIsNull(newRate.getBungalowId()); // System.out.println(adjacentList); // for (BungalowRate adjacent : adjacentList) { // if (adjacent.getId().equals(newRate.getId())) continue; // // // check adjacency: either before or after // if (newRate.getStayDateTo().plusDays(1).isEqual(adjacent.getStayDateFrom()) // || adjacent.getStayDateTo().plusDays(1).isEqual(newRate.getStayDateFrom())) { // // // merge the two ranges in memory first // LocalDate start = newRate.getStayDateFrom().isBefore(adjacent.getStayDateFrom()) // ? newRate.getStayDateFrom() // : adjacent.getStayDateFrom(); // LocalDate end = newRate.getStayDateTo().isAfter(adjacent.getStayDateTo()) // ? newRate.getStayDateTo() // : adjacent.getStayDateTo(); // // // create new merged row // BungalowRate mergedRate = new BungalowRate(); // mergedRate.setStayDateFrom(start); // mergedRate.setStayDateTo(end); // mergedRate.setClosedDate(null); // mergedRate.setValue(newRate.getValue()); // mergedRate.setNights(newRate.getNights()); // mergedRate.setBungalowId(newRate.getBungalowId()); // save(mergedRate); // // // now close the old rows // adjacent.setClosedDate(LocalDate.now()); // save(adjacent); // newRate.setClosedDate(LocalDate.now()); // save(newRate); // // // continue merging with newly created row // newRate = mergedRate; // merged = true; // break; // restart loop with updated newRate // } // } // } while (merged); // } // return "Everything done"; // } //


    /**
     * Handles overlapping date ranges:
     * - Finds all overlapping rates for the same bungalow
     * - Closes them (sets closed_date = today)
     * - Saves the new rate as the active one
     *
     * @param newRate New rate being inserted.
     * @return true if overlaps were found and handled, false if no overlaps exist.
     */
    public Boolean overLapping(BungalowRate newRate) {
        List<BungalowRate> listofoverlappers = rateRepo.findOverlappingRates(
                newRate.getBungalowId(), newRate.getStayDateFrom(), newRate.getStayDateTo());

        // Check if newRate.stayDateFrom is equal to stayDateTo of any existing active record
        List<BungalowRate> adjacentRates = rateRepo.findAdjacentOrMatchingRate(newRate)
                .map(Collections::singletonList)
                .orElse(Collections.emptyList());
        System.out.println(adjacentRates);
        for (BungalowRate b : adjacentRates) {
            if (newRate.getStayDateFrom().isEqual(b.getStayDateTo())) {
                // Found a record that ends exactly on the day before newRate starts, allow merge
                return false;
            }
        }

        if (!listofoverlappers.isEmpty()) {
            for (BungalowRate b : listofoverlappers) {
                b.setClosedDate(LocalDate.now());
                save(b);
            }
            newRate.setClosedDate(null);
            save(newRate);
            return true;
        } else {
            return false;
        }
    }

//    @Transactional
//    public List<BungalowRate> mergeAndSaveRates(BungalowRate RATE) {
//        System.out.println(RATE);
//        if(RATE.getId()!=null)
//        { save(RATE);}
//        List<BungalowRate> allActiveRates = rateRepo.findByClosedDateIsNull();
//        // Sort by bungalow, value, start date
//        allActiveRates.sort(Comparator
//                .comparing(BungalowRate::getBungalowId)
//                .thenComparing(BungalowRate::getValue)
//                .thenComparing(BungalowRate::getStayDateFrom));
//
//        List<BungalowRate> mergedRecords = new ArrayList<>();
//        Set<Integer> processed = new HashSet<>();
//
//        int i = 0;
//        while (i < allActiveRates.size()) {
//            BungalowRate first = allActiveRates.get(i);
//            if (processed.contains(first.getId())) {
//                i++;
//                continue;
//            }
//
//            List<BungalowRate> group = new ArrayList<>();
//            group.add(first);
//            processed.add(first.getId());
//
//            LocalDate mergedStart = first.getStayDateFrom();
//            LocalDate mergedEnd = first.getStayDateTo();
//            int bungalowId = first.getBungalowId();
//            double value = first.getValue();
//            int nights = first.getNights();
//
//            // Expand the group while the next record overlaps or touches the current merged range
//            for (int j = i + 1; j < allActiveRates.size(); j++) {
//                BungalowRate next = allActiveRates.get(j);
//                if (processed.contains(next.getId())) continue;
//
//                if (next.getBungalowId() != bungalowId || Double.compare(next.getValue(), value) != 0) {
//                    continue; // different bungalow or value
//                }
//
//                if (isMergeableRange(mergedStart, mergedEnd, next.getStayDateFrom(), next.getStayDateTo())) {
//                    group.add(next);
//                    processed.add(next.getId());
//
//                    // Expand merged range
//                    mergedStart = mergedStart.isBefore(next.getStayDateFrom()) ? mergedStart : next.getStayDateFrom();
//                    mergedEnd = mergedEnd.isAfter(next.getStayDateTo()) ? mergedEnd : next.getStayDateTo();
//                }
//            }
//
//            // Only create a merged record if group has more than 1 record
//            if (group.size() > 1) {
//                LocalDate today = LocalDate.now();
//
//                // Close all old records
//                for (BungalowRate oldRate : group) {
//                    oldRate.setClosedDate(today);
//                    rateRepo.save(oldRate);
//                }
//
//                // Create new merged record
//                BungalowRate merged = new BungalowRate();
//                merged.setBungalowId(bungalowId);
//                merged.setStayDateFrom(mergedStart);
//                merged.setStayDateTo(mergedEnd);
//                merged.setValue(value);
//                merged.setNights(nights);
//                merged.setClosedDate(null);
//
//                rateRepo.save(merged);
//                mergedRecords.add(merged);
//            }
//
//            i++;
//        }
//
//        return mergedRecords;
//    }
//
//    private boolean isMergeableRange(LocalDate start1, LocalDate end1, LocalDate start2, LocalDate end2) {
//        boolean adjacent = end1.plusDays(1).equals(start2) || end2.plusDays(1).equals(start1);
//        boolean overlapping = !end1.isBefore(start2) && !end2.isBefore(start1);
//        return adjacent || overlapping;
//    }


    /**
     * Updates an existing bungalow rate record, or creates a new one if it doesn't exist.
     *
     * <p>This method first validates the provided {@link BungalowRate} entity.
     * If a matching record exists in the database (based on ID), it updates all fields and saves the record.
     * After updating, it triggers merging logic to combine any adjacent or overlapping rates with the same value.
     * If the record does not exist, it calls {@code createRate(newRate)} to insert a new record.
     *
     * <p>Steps performed:
     * <ul>
     *   <li>✅ Validate input rate using {@link #validateBungalowRate(BungalowRate)}.</li>
     *   <li>🔍 Check if a rate with the given ID already exists.</li>
     *   <li>✏️ If exists → update and re-save the record.</li>
     *   <li>♻️ Merge adjacent/overlapping rates after update.</li>
     *   <li>🆕 If not exists → create a new record.</li>
     * </ul>
     *
     * @param newRate the {@link BungalowRate} object containing updated or new rate data.
     * @return a user-friendly status message indicating success or validation failure.
     */

    @Transactional
    public String updateRate(BungalowRate newRate) {
        // Step 1️⃣: Validation
        String validationError = validateBungalowRate(newRate);
        if (validationError != null) {
            return validationError;
        }
        normalizeRate(newRate);

        // Step 2️⃣: Find if record exists
        Optional<BungalowRate> existingOpt = rateRepo.findById(newRate.getId());

        // Step 3️⃣: If record exists → update it
        if (existingOpt.isPresent()) {
            BungalowRate existing = existingOpt.get();

            // Update all fields
            existing.setBungalowId(newRate.getBungalowId());
            existing.setNights(newRate.getNights());
            existing.setStayDateFrom(newRate.getStayDateFrom());
            existing.setStayDateTo(newRate.getStayDateTo());
            existing.setValue(newRate.getValue());
            existing.setClosedDate(newRate.getClosedDate());

            // Save updated record
            rateRepo.save(existing);
            System.out.println("✅ Existing record updated successfully.");
            mergeAndSaveRates(existing);

            return "✅ Rate updated successfully (with split/merge if applicable)";
        }

        // Step 5️⃣: If record doesn’t exist → create a new one
        System.out.println("🆕 No existing record found — creating a new rate instead.");
        return createRate(newRate);
    }



    /**
     * Merges adjacent or overlapping active rates having the same bungalow ID and value.
     *
     * <p>This method ensures data consistency by combining multiple contiguous or overlapping
     * {@link BungalowRate} records into a single continuous rate entry.
     *
     * <p>Steps performed:
     * <ul>
     *   <li>💾 Saves the provided rate first if it already exists (has an ID).</li>
     *   <li>📋 Fetches all active rates (where {@code closedDate IS NULL}).</li>
     *   <li>🧮 Sorts rates by bungalow ID, value, and stayDateFrom for sequential processing.</li>
     *   <li>🔗 Finds mergeable records with overlapping or adjacent date ranges and same value.</li>
     *   <li>🚫 Closes (sets closedDate = today) all old records that are being merged.</li>
     *   <li>🆕 Creates one new merged record covering the full date span.</li>
     * </ul>
     *
     * @param RATE the {@link BungalowRate} to be saved and checked for potential merging.
     * @return a list of merged {@link BungalowRate} records that were newly created after merging.
     */

    @Transactional
    public List<BungalowRate> mergeAndSaveRates(BungalowRate RATE) {
        System.out.println(RATE);
        normalizeRate(RATE);
        List<BungalowRate> mergedRecords = new ArrayList<>();

        // Step 1: Save RATE first if it has ID
        if (RATE.getId() != null) {
            save(RATE);
        }

        // Step 2: Get all active rates
        List<BungalowRate> allActiveRates = rateRepo.findByClosedDateIsNull();

        // Include the new RATE if it's not already in DB
        if (RATE.getId() == null) {
            allActiveRates.add(RATE);
        }

        // Step 3: Sort rates by bungalow, value, stayDateFrom
        allActiveRates.sort(Comparator
                .comparing(BungalowRate::getBungalowId)
                .thenComparing(BungalowRate::getValue)
                .thenComparing(BungalowRate::getStayDateFrom));

        Set<Integer> processed = new HashSet<>();
        int i = 0;

        while (i < allActiveRates.size()) {
            BungalowRate first = allActiveRates.get(i);

            if (processed.contains(first.getId())) {
                i++;
                continue;
            }

            List<BungalowRate> group = new ArrayList<>();
            group.add(first);
            processed.add(first.getId());

            LocalDate mergedStart = first.getStayDateFrom();
            LocalDate mergedEnd = first.getStayDateTo();
            int bungalowId = first.getBungalowId();
            double value = first.getValue();
            int nights = first.getNights();

            boolean mergedSomething;

            // Repeat merging until no more adjacent/overlapping rates
            do {
                mergedSomething = false;

                for (BungalowRate candidate : allActiveRates) {
                    if (processed.contains(candidate.getId())) continue;

                    if (candidate.getBungalowId() != bungalowId || Double.compare(candidate.getValue(), value) != 0)
                        continue;

                    if (isMergeableRange(mergedStart, mergedEnd, candidate.getStayDateFrom(), candidate.getStayDateTo())) {
                        group.add(candidate);
                        processed.add(candidate.getId());

                        if (candidate.getStayDateFrom().isBefore(mergedStart)) mergedStart = candidate.getStayDateFrom();
                        if (candidate.getStayDateTo().isAfter(mergedEnd)) mergedEnd = candidate.getStayDateTo();

                        mergedSomething = true;
                    }
                }

            } while (mergedSomething);

            // Only create a merged record if group has more than 1 rate
            if (group.size() > 1) {
                LocalDate today = LocalDate.now();

                // Close all old records
                for (BungalowRate oldRate : group) {
                    oldRate.setClosedDate(today);
                    rateRepo.save(oldRate);
                }

                // Create new merged record
                BungalowRate merged = new BungalowRate();
                merged.setBungalowId(bungalowId);
                merged.setStayDateFrom(mergedStart);
                merged.setStayDateTo(mergedEnd);
                merged.setValue(value);
                merged.setNights(nights);
                merged.setClosedDate(null);

                rateRepo.save(merged);
                mergedRecords.add(merged);
            }

            i++;
        }

        return mergedRecords;
    }

    /**
     * Determines whether two date ranges are mergeable — i.e., overlapping, adjacent, or consecutive.
     *
     * <p>This method allows merging of ranges that either overlap, touch, or are one day apart.
     *
     * @param start1 the start date of the first range.
     * @param end1 the end date of the first range.
     * @param start2 the start date of the second range.
     * @param end2 the end date of the second range.
     * @return {@code true} if both ranges can be merged (touching, overlapping, or consecutive); {@code false} otherwise.
     */

    private boolean isMergeableRange(LocalDate start1, LocalDate end1, LocalDate start2, LocalDate end2) {
        boolean adjacentOrTouching =
                !end1.isBefore(start2) && !end2.isBefore(start1);  // includes overlap and touching (end1 == start2)
        boolean consecutive =
                end1.equals(start2) || end2.equals(start1) ||
                        end1.plusDays(1).equals(start2) || end2.plusDays(1).equals(start1);
        return adjacentOrTouching || consecutive;
    }



    /**
     * Calculates the total price for a stay in a bungalow between two dates based on applicable rates.
     *
     * <p>Each active rate (where {@code closedDate IS NULL}) is checked for overlap with the given stay period.
     * For every overlapping day, the corresponding rate value is multiplied by the number of nights
     * covered by that rate to accumulate the total cost.
     *
     * @param bungalowId the ID of the bungalow whose rate is to be used.
     * @param stayFrom the start date of the stay period (inclusive).
     * @param stayTo the end date of the stay period (exclusive or checkout date).
     * @return the total calculated price for the stay period; 0 if no applicable rate exists.
     */

    public long calculatePrice(int bungalowId, LocalDate stayFrom, LocalDate stayTo) {
        // Fetch all active rates for the bungalow
        List<BungalowRate> rates = rateRepo.findByBungalowIdAndClosedDateIsNull(bungalowId);

        long totalPrice = 0;

        for (BungalowRate rate : rates) {
            // Find overlap between stay period and rate period
            LocalDate start = stayFrom.isAfter(rate.getStayDateFrom()) ? stayFrom : rate.getStayDateFrom();
            LocalDate end = stayTo.minusDays(1).isBefore(rate.getStayDateTo()) ? stayTo.minusDays(1) : rate.getStayDateTo();

            if (!start.isAfter(end)) { // only if there is an overlap
                long nights = start.until(end).getDays() + 1;
                totalPrice += nights * rate.getValue();
            }
        }

        return totalPrice;
    }


    //IMPORT AND EXPORT METHODS HERE

    // import from excel to db
    /**
     * Imports bungalow rate records from an Excel file and inserts or updates them in the database.
     *
     * <p>Expected Excel structure (columns):
     * <pre>
     * | BUNGALOW_ID | CLOSED_DATE | NIGHTS | STAY_DATE_FROM | STAY_DATE_TO | VALUE |
     * </pre>
     *
     * <p>For each row:
     * <ul>
     *   <li>📅 Converts date and numeric cells safely using helper methods.</li>
     *   <li>🔍 Determines if rate requires splitting, merging, or direct saving.</li>
     *   <li>✂️ If a rate spans multiple months → triggers {@code splitting()} logic.</li>
     *   <li>🔗 If a rate is mergeable → invokes {@link #mergeAndSaveRates(BungalowRate)}.</li>
     *   <li>💾 Otherwise, performs a normal save (if not overlapping).</li>
     * </ul>
     *
     * @param file the Excel file containing bungalow rate data.
     * @throws IOException if there is any problem reading the file or parsing data.
     */

    @Transactional
    public void importRatesFromExcel(MultipartFile file) throws IOException {
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null) continue;

                BungalowRate rate = new BungalowRate();

                rate.setStayDateFrom(getLocalDate(row.getCell(4)));  // stay_date_from
                rate.setStayDateTo(getLocalDate(row.getCell(5)));    // stay_date_to
                rate.setClosedDate(getLocalDate(row.getCell(2)));    // closed_date

                rate.setNights((int) getNumericValue(row.getCell(3)));      // nights
                rate.setValue(getNumericValue(row.getCell(6)));              // value
                rate.setBungalowId((int) getNumericValue(row.getCell(1))); // bungalow_id
                normalizeRate(rate);

                Optional<BungalowRate> OptionalSplittingObject = findRate(rate);

                // Check if new rate needs splitting across two months
                Optional<BungalowRate> OptionalSplittingObject2 = findRate2(rate);

                // Check if new rate can merge with an existing rate
                Optional<BungalowRate> OptionalMergingObject = mergingobject(rate);

                // --- SPLITTING ---
                if (OptionalSplittingObject.isPresent() || OptionalSplittingObject2.isPresent()) {
                    System.out.println("Splitting is running");

                    // If splitting applies, run the splitting logic
                    if (OptionalSplittingObject.isPresent()) {
                        splitting(OptionalSplittingObject.get(), rate);
                    } else {
                        splitting(OptionalSplittingObject2.get(), rate);
                    }
                }

                // --- MERGING ---
                else if (OptionalMergingObject.isPresent()) {
                    System.out.println("Merging is running");
                    //rateService.merging(newRate);
                    mergeAndSaveRates(rate);
                }

                // --- NORMAL SAVE (no splitting or merging) ---
                else {
                    System.out.println("Both are empty");
                    // Check if it overlaps with existing rates
                    if (overLapping(rate)) {
                      System.out.println("Overlapping avoided"); // avoid saving overlapping rate
                    } else {
                        System.out.println("Normal Save is running");
                        save(rate); // save normally
                    }
                }

            }
        }
    }

    // Helper to safely parse numeric cells
    /**
     * Safely extracts a numeric value from an Excel cell.
     *
     * <p>Handles both numeric and string-formatted numeric cells.
     * If the cell is null or contains invalid data, returns 0.
     *
     * @param cell the Excel cell to extract value from.
     * @return the parsed double value; 0 if null or invalid.
     * @throws IllegalArgumentException if the string cannot be parsed into a number.
     */

    private double getNumericValue(Cell cell) {
        if (cell == null) return 0;
        if (cell.getCellType() == CellType.NUMERIC) return cell.getNumericCellValue();
        if (cell.getCellType() == CellType.STRING) {
            try {
                return Double.parseDouble(cell.getStringCellValue().trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Invalid numeric value: " + cell.getStringCellValue());
            }
        }
        return 0;
    }

    /**
     * Safely extracts a {@link LocalDate} from an Excel cell.
     *
     * <p>Supports both date-formatted and string-formatted cells.
     * Returns {@code null} for empty or invalid cells.
     *
     * @param cell the Excel cell containing the date.
     * @return the parsed {@link LocalDate}, or {@code null} if not valid.
     */

    // Helper to safely parse dates
    private LocalDate getLocalDate(Cell cell) {
        if (cell == null) return null;
        if (cell.getCellType() == CellType.NUMERIC) {
            if (DateUtil.isCellDateFormatted(cell)) {
                return cell.getLocalDateTimeCellValue().toLocalDate();
            }
        } else if (cell.getCellType() == CellType.STRING) {
            return LocalDate.parse(cell.getStringCellValue().trim());
        }
        return null;
    }

    //EXPORT -------------------
    /**
     * Exports all bungalow rate records from the database into an Excel (.xlsx) file.
     *
     * <p>Creates a workbook with the following columns:
     * <pre>
     * ID | STAY_DATE_FROM | STAY_DATE_TO | NIGHTS | VALUE | BUNGALOW_ID | CLOSED_DATE
     * </pre>
     *
     * <p>Each {@link BungalowRate} record is written to a new row.
     * The resulting file is written to a {@link ByteArrayInputStream} for download or API response.
     *
     * @return a {@link ByteArrayInputStream} representing the Excel file content.
     * @throws IOException if any error occurs while writing the Excel workbook.
     */

    public ByteArrayInputStream exportRatesToExcel() throws IOException {
        List<BungalowRate> rates = rateRepo.findAll();

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("BungalowRates");

            // Header row
            Row header = sheet.createRow(0);
            String[] columns = {"ID", "STAY_DATE_FROM", "STAY_DATE_TO", "NIGHTS", "VALUE", "BUNGALOW_ID", "CLOSED_DATE"};
            for (int i = 0; i < columns.length; i++) {
                header.createCell(i).setCellValue(columns[i]);
            }

            // Data rows
            int rowIdx = 1;
            for (BungalowRate rate : rates) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(rate.getId());
                row.createCell(1).setCellValue(rate.getBungalowId());
                row.createCell(2).setCellValue(rate.getClosedDate() != null ? rate.getClosedDate().toString() : "");
                row.createCell(3).setCellValue(rate.getNights());
                row.createCell(4).setCellValue(rate.getStayDateFrom().toString());
                row.createCell(5).setCellValue(rate.getStayDateTo().toString());
                row.createCell(6).setCellValue(rate.getValue());

            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            return new ByteArrayInputStream(out.toByteArray());
        }
    }

    /**
     * Validates the fields of a {@link BungalowRate} object before saving or updating.
     *
     * <p>Ensures all business and data integrity rules are satisfied:
     * <ul>
     *   <li>🏠 {@code bungalowId} must be positive and not null.</li>
     *   <li>🌙 {@code nights} must be an integer greater than zero.</li>
     *   <li>📅 {@code stayDateFrom} and {@code stayDateTo} must not be null and must follow yyyy-MM-dd format.</li>
     *   <li>📅 {@code stayDateFrom} must be before {@code stayDateTo}.</li>
     *   <li>💰 {@code value} must be positive.</li>
     *   <li>📅 {@code closedDate} (if present) cannot be before {@code stayDateFrom}.</li>
     *   <li>⚠️ Prevents duplicate active rate records.</li>
     * </ul>
     *
     * @param rate the {@link BungalowRate} entity to validate.
     * @return a descriptive validation error message if invalid, or {@code null} if all checks pass.
     */

    // ✅ Validation logic
    public String validateBungalowRate(BungalowRate rate) {
        // ✅ 1. Bungalow ID validation
        if (rate.getBungalowId() == null || rate.getBungalowId() <= 0) {
            return "❌ Invalid bungalow ID. It must be a positive integer.";
        }

        // ✅ 2. Nights validation — must be integer and positive
        if (rate.getNights() == null || rate.getNights() <= 0) {
            return "❌ Invalid nights value. Nights must be greater than zero.";
        }

        // Extra safeguard: ensure nights is integer (no decimals)
        double nightsCheck = rate.getNights();
        if (nightsCheck % 1 != 0) {
            return "❌ Invalid nights value. Nights must be a whole number (no decimals).";
        }

        // ✅ 3. Stay dates must not be null
        if (rate.getStayDateFrom() == null || rate.getStayDateTo() == null) {
            return "❌ Stay date fields cannot be null.";
        }

        // ✅ 4. Date format check (yyyy-MM-dd)
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
        try {
            // Ensure trimming removes unwanted spaces before parsing
            String fromStr = rate.getStayDateFrom().toString().trim();
            String toStr = rate.getStayDateTo().toString().trim();
            LocalDate.parse(fromStr, formatter);
            LocalDate.parse(toStr, formatter);
        } catch (DateTimeParseException e) {
            return "❌ Invalid date format. Dates must follow 'yyyy-MM-dd' (no spaces, correct format).";
        }

        // ✅ 5. Date sequence validation
        if (!rate.getStayDateFrom().isBefore(rate.getStayDateTo())) {
            return "❌ Invalid stay date range. 'stayDateFrom' must be before 'stayDateTo'.";
        }

        // ✅ 6. Value validation
        try {
            if (rate.getValue() <= 0) {
                return "❌ Invalid rate value. It must be greater than zero.";
            }
        } catch (Exception e) {
            return "❌ Invalid rate value. Must be a numeric value (not text).";
        }

        // ✅ 7. Closed date validation
        if (rate.getClosedDate() != null) {
            // Ensure closedDate is formatted properly
            try {
                String closedStr = rate.getClosedDate().toString().trim();
                LocalDate.parse(closedStr, formatter);
            } catch (DateTimeParseException e) {
                return "❌ Invalid closedDate format. Must follow 'yyyy-MM-dd' (no spaces).";
            }

            // Ensure closedDate is not before stayDateFrom
            if (rate.getClosedDate().isBefore(rate.getStayDateFrom())) {
                return "❌ Invalid closed date. It cannot be before stayDateFrom.";
            }
        }

        // ✅ 8. Duplicate check (prevent identical active records)
        List<BungalowRate> existingRates = rateRepo.findAll();
        for (BungalowRate existing : existingRates) {
            if (existing.getClosedDate() == null &&
                    existing.getBungalowId().equals(rate.getBungalowId()) &&
                    existing.getNights().equals(rate.getNights()) &&
                    existing.getStayDateFrom().equals(rate.getStayDateFrom()) &&
                    existing.getStayDateTo().equals(rate.getStayDateTo()) &&
                    Objects.equals(existing.getValue(), rate.getValue())) {
                return "⚠️ Duplicate rate detected. This bungalow rate already exists and is active.";
            }
        }

        // ✅ Passed all checks
        return null;
    }

    /**
     * Normalizes the rate value to a single-night pricing model.
     *
     * <p>This method ensures that all {@link BungalowRate} entries represent a
     * per-night rate rather than a multi-night total. If the rate covers more
     * than one night, it divides the total value evenly by the number of nights
     * and updates the entity to reflect a single-night rate.</p>
     *
     * <p>This normalization helps maintain consistency in pricing calculations,
     * especially when performing nightly computations across varying stay lengths.</p>
     *
     * @param rate the {@link BungalowRate} entity to normalize; must have
     *             non-null {@code nights} and {@code value} fields
     */

    private void normalizeRate(BungalowRate rate) {
        if (rate.getNights() > 1) {
            double perNightValue = rate.getValue() / rate.getNights();
            rate.setNights(1);
            rate.setValue(perNightValue);
        }
    }

}
