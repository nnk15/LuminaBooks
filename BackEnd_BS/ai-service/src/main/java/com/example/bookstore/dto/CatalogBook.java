package com.example.bookstore.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public class CatalogBook {
    private Long bookId;
    private String title;
    private String description;
    private List<String> authors;
    private List<String> categories;
    private List<Long> categoryIds;
    private BigDecimal price;
    private Integer discountPercent;
    private String coverImage;
    private Integer stockQuantity;
    private Integer sold;
    private Double averageRating;
    private Long reviewCount;
}
