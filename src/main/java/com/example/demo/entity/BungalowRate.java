package com.example.demo.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;

/**
 * Entity class representing the **bungalow_rate** table.
 *
 * <p>This entity stores pricing information for a bungalow based on stay dates.
 * Each record defines a continuous date range with a fixed nightly rate.
 * Records can be open (active) or closed (historical) depending on whether the
 * {@code closedDate} field is null.
 *
 * <h3>Business Rules:</h3>
 * <ul>
 *   <li>Each bungalow can have multiple rate periods, but no overlapping active ones.</li>
 *   <li>When rates are updated or merged, old ones are marked closed via {@code closedDate}.</li>
 *   <li>Rates with the same value and consecutive or overlapping dates may be merged.</li>
 * </ul>
 *
 * <p>Used throughout the application for:
 * <ul>
 *   <li>💰 Price calculation for stay periods.</li>
 *   <li>📈 Rate management (create, update, split, merge).</li>
 *   <li>📤 Import/export operations from Excel.</li>
 * </ul>
 *
 * <p><b>Database Table:</b> {@code bungalow_rate}</p>
 */
@Entity
@Getter
@Setter
@Table(name = "bungalow_rate")
public class BungalowRate {

    /**
     * Primary key identifier for the bungalow rate.
     *
     * <p>Auto-generated using database identity strategy.
     * This uniquely identifies each rate record in the table.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /**
     * The start date of the stay period when this rate becomes applicable.
     *
     * <p>Cannot be null. Must be before {@link #stayDateTo}.
     */
    @Column(name = "stay_date_from", nullable = false)
    private LocalDate stayDateFrom;

    /**
     * The end date of the stay period (inclusive) when this rate remains applicable.
     *
     * <p>Cannot be null. Must be after {@link #stayDateFrom}.
     */
    @Column(name = "stay_date_to", nullable = false)
    private LocalDate stayDateTo;

    /**
     * The date on which this rate record was closed or superseded.
     *
     * <p>If {@code null}, the rate is considered active.
     * Once closed, it remains in history for audit and reference purposes.
     */
    @Column(name = "closed_date")
    private LocalDate closedDate;

    /**
     * Number of nights applicable to this rate.
     *
     * <p>Typically represents the minimum stay duration or the base unit for calculation.
     * Must be a positive integer.
     */
    @Column(name = "nights", nullable = false)
    private Integer nights;

    /**
     * The monetary value (rate) applied per night within the defined date range.
     *
     * <p>Must be a positive decimal number.
     */
    @Column(name = "value", nullable = false)
    private Double value;

    /**
     * Foreign key reference to the associated bungalow.
     *
     * <p>Represents which bungalow this rate belongs to.
     * Must correspond to a valid bungalow record in the related table.
     */
    @Column(name = "bungalow_id", nullable = false)
    private Integer bungalowId;

    /**
     * Default no-args constructor.
     *
     * <p>Required by JPA for entity initialization.
     */
    public BungalowRate() {
    }

    /**
     * Returns a readable string representation of this bungalow rate.
     *
     * @return a string containing key details such as ID, dates, rate value, and bungalow ID.
     */
    @Override
    public String toString() {
        return "BungalowRate{" +
                "id=" + id +
                ", stayDateFrom=" + stayDateFrom +
                ", stayDateTo=" + stayDateTo +
                ", closedDate=" + closedDate +
                ", nights=" + nights +
                ", value=" + value +
                ", bungalowId=" + bungalowId +
                '}';
    }
}
