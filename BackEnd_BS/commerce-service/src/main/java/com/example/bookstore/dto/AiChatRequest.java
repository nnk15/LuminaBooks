package com.example.bookstore.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AiChatRequest {

    @NotBlank(message = "Tin nhắn không được để trống")
    @Size(max = 1000, message = "Tin nhắn tối đa 1000 ký tự")
    private String message;

    @Size(max = 128, message = "Mã phiên hội thoại không hợp lệ")
    private String interactionId;

    private Long currentBookId;

    @Size(max = 200, message = "Đường dẫn trang không hợp lệ")
    private String currentPath;
}
