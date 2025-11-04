package com.example.demo.repo;

import com.example.demo.entity.BungalowRate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Repository interface for managing {@link BungalowRate} entities.
 * Provides CRUD operations and custom queries related to bungalow rate records.
 */
@Repository
public interface RateRepo extends JpaRepository<BungalowRate, Integer> {

    /**
     * Retrieves all active (non-closed) rates for a specific bungalow.
     *
     * @param bungalowId ID of the bungalow
     * @return List of {@link BungalowRate} entries that are active
     */
    List<BungalowRate> findByBungalowIdAndClosedDateIsNull(Integer bungalowId);

    /**
     * Retrieves all rates that are active (i.e., closedDate is NULL).
     *
     * @return List of active {@link BungalowRate} records
     */
    List<BungalowRate> findByClosedDateIsNull();

    /**
     * Finds a rate by its unique ID.
     *
     * @param id The rate's primary key
     * @return Optional containing the {@link BungalowRate} if found
     */
    Optional<BungalowRate> findById(Integer id);

    /**
     * Finds a rate that fully encloses the provided date range for a given bungalow.
     * (Used to detect existing rates covering a new rate’s entire duration.)
     *
     * @param startDate  Start date of the stay period
     * @param endDate    End date of the stay period
     * @param bungalowId ID of the bungalow
     * @return Optional containing the enclosing {@link BungalowRate}, if found
     */
    @Query("""
        SELECT b FROM BungalowRate b
        WHERE b.stayDateFrom <= :startDate
          AND b.stayDateTo >= :endDate
          AND b.bungalowId = :bungalowId
          AND b.closedDate IS NULL
        """)
    Optional<BungalowRate> findEnclosingRate(
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("bungalowId") Integer bungalowId
    );

    /**
     * Finds a rate that overlaps with the given date (for splitting the record into two parts).
     * Typically used when a new rate starts or ends in the middle of an existing one.
     *
     * @param date A date within the overlap period
     * @return Optional containing the overlapping {@link BungalowRate}, if found
     */
    @Query("""
        SELECT b 
        FROM BungalowRate b 
        WHERE b.stayDateFrom < :date
          AND b.stayDateTo > :date
          AND b.closedDate IS NULL
        """)
    Optional<BungalowRate> SplittingObject2(@Param("date") LocalDate date);

    /**
     * Finds a rate that partially overlaps a given date range (for left-side splitting).
     * Used when a new rate overlaps part of an existing one.
     *
     * @param startDate  Start of the new rate
     * @param endDate    End of the new rate
     * @param bungalowId Bungalow ID
     * @return Optional containing the partially overlapping {@link BungalowRate}
     */
    @Query("""
        SELECT b FROM BungalowRate b
        WHERE b.stayDateFrom <= :startDate
          AND b.stayDateTo > :startDate
          AND b.stayDateTo < :endDate
          AND b.stayDateFrom < :endDate
          AND b.bungalowId = :bungalowId
          AND b.closedDate IS NULL
        """)
    Optional<BungalowRate> spilttingobject(
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("bungalowId") Integer bungalowId
    );

    /**
     * Finds a rate that is adjacent to or matches the new rate (for possible merging).
     * It checks:
     * - If an existing rate ends the day before the new rate starts.
     * - If an existing rate starts the day after the new rate ends.
     * - If the start/end dates exactly match.
     *
     * @param newRate New {@link BungalowRate} record to be compared
     * @return Optional containing an adjacent or matching {@link BungalowRate}, if found
     */
    @Query(value = """
    SELECT * 
    FROM bungalow_rate b
    WHERE b.bungalow_id = :#{#newRate.bungalowId}
      AND b.nights = :#{#newRate.nights}
      AND b.value = :#{#newRate.value}
      AND b.closed_date IS NULL
      AND (
            -- Adjacent: newRate starts the day after an existing rate ends
            DATE_ADD(b.stay_date_to, INTERVAL 1 DAY) = :#{#newRate.stayDateFrom}
            -- Adjacent: newRate ends the day before an existing rate starts
         OR DATE_SUB(b.stay_date_from, INTERVAL 1 DAY) = :#{#newRate.stayDateTo}
            -- Exact matching dates
         OR b.stay_date_from = :#{#newRate.stayDateFrom}
         OR b.stay_date_to = :#{#newRate.stayDateTo}
            -- New condition: newRate starts exactly when an existing rate ends
         OR b.stay_date_to = :#{#newRate.stayDateFrom}
      )
    LIMIT 1
    """, nativeQuery = true)
    Optional<BungalowRate> findAdjacentOrMatchingRate(@Param("newRate") BungalowRate newRate);

    /**
     * Finds a rate by bungalow ID and exact start date.
     *
     * @param bungalowId ID of the bungalow
     * @param stayDateFrom Start date of the stay
     * @return Optional containing the {@link BungalowRate} if found
     */
    Optional<BungalowRate> findByBungalowIdAndStayDateFromAndClosedDateIsNull(Integer bungalowId, LocalDate stayDateFrom);

    /**
     * Finds a rate by bungalow ID and exact end date.
     *
     * @param bungalowId ID of the bungalow
     * @param stayDateTo End date of the stay
     * @return Optional containing the {@link BungalowRate} if found
     */
    Optional<BungalowRate> findByBungalowIdAndStayDateToAndClosedDateIsNull(Integer bungalowId, LocalDate stayDateTo);

    /**
     * Retrieves all rates that overlap a given date range for a bungalow.
     * Used to detect conflicts or find applicable rates for a booking period.
     *
     * @param bungalowId Bungalow ID
     * @param startDate  Start of range
     * @param endDate    End of range
     * @return List of overlapping {@link BungalowRate} records
     */
    @Query("""
    SELECT b FROM BungalowRate b
    WHERE b.bungalowId = :bungalowId
      AND b.stayDateFrom <= :endDate
      AND b.stayDateTo >= :startDate
""")
    List<BungalowRate> findOverlappingRates(
            @Param("bungalowId") Integer bungalowId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    /**
     * Retrieves all distinct bungalow IDs from the rate table.
     * Useful for bulk operations or data aggregation.
     *
     * @return List of unique bungalow IDs
     */
    @Query("SELECT DISTINCT b.bungalowId FROM BungalowRate b")
    List<Integer> findDistinctBungalowIds();

}
