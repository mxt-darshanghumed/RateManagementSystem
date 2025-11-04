package com.example.demo.DTO;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PriceRequest {
    private int bungalowId;
    private String stayFrom;  // in format "yyyy-MM-dd"
    private String stayTo;    // in format "yyyy-MM-dd"

}
