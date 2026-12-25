package com.example.bookstore.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InternalAiContextResponse {
    private InternalAiBookDto currentBook;
    private List<InternalAiReviewDto> currentBookReviews;
    private List<InternalAiBookDto> books;
    private List<String> categories;
    private List<InternalAiVoucherDto> vouchers;
}
