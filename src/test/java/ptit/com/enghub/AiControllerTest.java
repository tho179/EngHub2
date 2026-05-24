package ptit.com.enghub.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

// Import đúng package DTO
import ptit.com.enghub.dto.request.AiWordRequest;
import ptit.com.enghub.dto.request.aiRequest.ScoreWritingRequest;
import ptit.com.enghub.dto.response.AiWordResponse;
import ptit.com.enghub.dto.response.aiResponse.ChatbotResponse;
import ptit.com.enghub.service.AIService;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AiControllerTest {

    @InjectMocks
    private AiController aiController;

    @Mock
    private AIService aiService;

    private MockMvc mockMvc;
    private ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        // Thiết lập MockMvc Standalone để test Controller Layer độc lập
        // Gắn kèm GlobalExceptionHandler giả lập để bắt IllegalArgumentException trả về 400
        mockMvc = MockMvcBuilders.standaloneSetup(aiController)
                .setControllerAdvice(new GlobalExceptionHandlerMock())
                .build();
    }

    // Xử lý lỗi giả lập để khớp với nghiệp vụ Spring Boot
    @ControllerAdvice
    static class GlobalExceptionHandlerMock {
        @ExceptionHandler(IllegalArgumentException.class)
        public ResponseEntity<String> handleIllegalArgument(IllegalArgumentException ex) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ex.getMessage());
        }
        @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
        public ResponseEntity<String> handleJsonParseError(Exception ex) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Sai định dạng dữ liệu (Enum không hợp lệ)");
        }
    }

    // =========================================================================
    // 1. KIỂM THỬ LOGIC VALIDATE CHẾ ĐỘ CHAT (TC-AIC-01 -> TC-AIC-03)
    // =========================================================================

    @Test
    @DisplayName("TC-AIC-01: Tốt - Chat với chế độ hợp lệ (GREETING)")
    void testChatEndpoint_HappyPath() throws Exception {
        // Given: Tạo chuỗi JSON gửi lên hợp lệ
        String requestJson = """
            {
                "message": "Hello AI",
                "mode": "GREETING"
            }
            """;

        ChatbotResponse mockResp = new ChatbotResponse();
        when(aiService.sendMessage(any(), any())).thenReturn(mockResp);

        // When & Then: Bắn API và kỳ vọng trả về 200 OK
        mockMvc.perform(post("/api/chatbot/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isOk());

        // Verify: Đảm bảo Service được gọi đúng 1 lần
        verify(aiService, times(1)).sendMessage(any(), any());
    }

    @Test
    @DisplayName("TC-AIC-02: Lỗi - Chat với chế độ không tồn tại (HACKER_MODE)")
    void testChatEndpoint_InvalidEnumMode() throws Exception {
        // Given: Cố tình truyền một chế độ không có trong Enum
        String requestJson = """
            {
                "message": "Hello AI",
                "mode": "HACKER_MODE"
            }
            """;

        // When & Then: API phải bị chặn ngay từ cửa và văng lỗi 400 Bad Request
        mockMvc.perform(post("/api/chatbot/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isBadRequest());

        // Verify: Service không được gọi  --> Tiết kiệm API
        verify(aiService, never()).sendMessage(any(), any());
    }

    @Test
    @DisplayName("TC-AIC-03: Lỗi - Không truyền chế độ Chat")
    void testChatEndpoint_MissingMode() throws Exception {
        // Given: JSON bị thiếu trường "mode" (hoặc truyền null)
        String requestJson = """
            {
                "message": "Hello AI",
                "mode": null
            }
            """;

        // Giả lập lỗi ném ra từ tầng Controller nếu thiếu Enum
        mockMvc.perform(post("/api/chatbot/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isBadRequest());

        verify(aiService, never()).sendMessage(any(), any());
    }

    // =========================================================================
    // 2. KIỂM THỬ LOGIC VALIDATE NỘI DUNG VIẾT (TC-AIC-04 -> TC-AIC-06)
    // =========================================================================

    @Test
    @DisplayName("TC-AIC-04: Tốt - Bài viết đạt độ dài tối thiểu")
    void testValidateWritingContent_HappyPath() {
        String content = "This is a sentence with more than ten words to ensure the validation passes successfully.";
        assertDoesNotThrow(() -> aiController.validateWritingContent(content));
    }

    @Test
    @DisplayName("TC-AIC-05: Lỗi - Bài viết quá ngắn (< 10 từ)")
    void testValidateWritingContent_TooShort() {
        String shortContent = "I am a student."; // 4 từ
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> {
            aiController.validateWritingContent(shortContent);
        });
        assertEquals("Bài viết quá ngắn (tối thiểu 10 từ)", ex.getMessage());
    }

    @Test
    @DisplayName("TC-AIC-06: Lỗi - Nội dung bài viết trống")
    void testValidateWritingContent_Blank() {
        assertThrows(IllegalArgumentException.class, () -> aiController.validateWritingContent("   "));
    }

    // =========================================================================
    // 3. KIỂM THỬ ĐIỀU PHỐI ENDPOINT (TC-AIC-07 -> TC-AIC-08)
    // =========================================================================

    @Test
    @DisplayName("TC-AIC-07: Tốt - Controller gọi đúng Service với JSON Body")
    void testEndpointDelegation_SuggestWords() throws Exception {
        // Given: Sử dụng Builder của AiWordRequest bạn đã cung cấp
        AiWordRequest reqDto = AiWordRequest.builder()
                .word("environment")
                .build();

        AiWordResponse mockResp = new AiWordResponse();
        when(aiService.suggestWord(anyString())).thenReturn(mockResp);

        // When & Then
        mockMvc.perform(post("/api/suggest-words")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reqDto)))
                .andExpect(status().isOk());

        // Verify: Chắc chắn Service được gọi đúng 1 lần với từ khóa "environment"
        verify(aiService, times(1)).suggestWord(eq("environment"));
    }

    @Test
    @DisplayName("TC-AIC-08: Lỗi - Fail-Fast: Chặn lỗi tại Controller, không gọi Service")
    void testEndpointDelegation_ScoreWriting_FailFast() throws Exception {
        // Given: Nội dung vi phạm logic (quá ngắn)
        ScoreWritingRequest reqDto = new ScoreWritingRequest();
        reqDto.setContent("Short");

        // When & Then
        mockMvc.perform(post("/api/score-writing")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reqDto)))
                .andExpect(status().isBadRequest()); // Phải trả về 400

        // Verify: Service tuyệt đối không được thực thi (Tiết kiệm tài nguyên AI)
        verify(aiService, never()).scoreWriting(any());
    }
}