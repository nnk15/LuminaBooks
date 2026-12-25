package com.example.bookstore.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public class CatalogContext {
    private CatalogBook currentBook;
    private List<CatalogReview> currentBookReviews;
    private List<CatalogBook> books;
    private List<String> categories;
    private List<CatalogVoucher> vouchers;

    public static CatalogContext empty() {
        return CatalogContext.builder()
                .currentBookReviews(List.of())
                .books(List.of())
                .categories(List.of())
                .vouchers(List.of())
                .build();
    }
}
