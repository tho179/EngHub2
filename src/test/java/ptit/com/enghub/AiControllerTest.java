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
    @DisplayName("TC-AIC-01: Tốt - Chế độ hợp lệ (GREETING và IELTS_EXAMINER)")
    void testValidateChatMode_HappyPath() {
        // mode = "GREETING" → không ném exception nào
        assertDoesNotThrow(() -> aiController.validateChatMode("GREETING"));

        // mode = "IELTS_EXAMINER" → không ném exception nào
        assertDoesNotThrow(() -> aiController.validateChatMode("IELTS_EXAMINER"));
    }

    @Test
    @DisplayName("TC-AIC-02: Lỗi - Chế độ sai chính tả hoặc không tồn tại")
    void testValidateChatMode_InvalidMode() {
        // mode = "HACKER_MODE" → ném IllegalArgumentException
        IllegalArgumentException ex1 = assertThrows(IllegalArgumentException.class,
                () -> aiController.validateChatMode("HACKER_MODE"));
        assertEquals("Chế độ hội thoại không hợp lệ", ex1.getMessage());

        // mode = "greeting" (sai in hoa/thường) → cũng phải bị chặn
        IllegalArgumentException ex2 = assertThrows(IllegalArgumentException.class,
                () -> aiController.validateChatMode("greeting"));
        assertEquals("Chế độ hội thoại không hợp lệ", ex2.getMessage());
    }

    @Test
    @DisplayName("TC-AIC-03: Lỗi - Không truyền chế độ (null hoặc rỗng)")
    void testValidateChatMode_EmptyMode() {
        // mode = null → ném IllegalArgumentException
        IllegalArgumentException ex1 = assertThrows(IllegalArgumentException.class,
                () -> aiController.validateChatMode(null));
        assertEquals("Chế độ không được để trống", ex1.getMessage());

        // mode = "" → ném IllegalArgumentException
        IllegalArgumentException ex2 = assertThrows(IllegalArgumentException.class,
                () -> aiController.validateChatMode(""));
        assertEquals("Chế độ không được để trống", ex2.getMessage());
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
    @DisplayName("TC-AIC-06: Lỗi - Bài viết toàn khoảng trắng hoặc rỗng")
    void testValidateWritingContent_Blank() {
        // content = "    " → ném IllegalArgumentException
        IllegalArgumentException ex1 = assertThrows(IllegalArgumentException.class,
                () -> aiController.validateWritingContent("    "));
        assertEquals("Nội dung bài viết không được để trống", ex1.getMessage());

        // content = null → ném IllegalArgumentException
        IllegalArgumentException ex2 = assertThrows(IllegalArgumentException.class,
                () -> aiController.validateWritingContent(null));
        assertEquals("Nội dung bài viết không được để trống", ex2.getMessage());
    }

    // =========================================================================
    // 3. KIỂM THỬ ĐIỀU PHỐI ENDPOINT (TC-AIC-07 -> TC-AIC-08)
    // =========================================================================

    @Test
    @DisplayName("TC-AIC-07: Tốt - Controller gọi đúng Service với JSON Body")
    void testEndpointDelegation_SuggestWords() throws Exception {
        // Given: Sử dụng Builder của AiWordRequest bạn đã cung cấp
        AiWordRequest reqDto = AiWordRequest.builder()
                .word("tech")
                .build();

        AiWordResponse mockResp = new AiWordResponse();
        when(aiService.suggestWord(anyString())).thenReturn(mockResp);

        // When & Then
        mockMvc.perform(post("/api/suggest-words")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reqDto)))
                .andExpect(status().isOk());

        // Verify: Chắc chắn Service được gọi đúng 1 lần với từ khóa "environment"
        verify(aiService, times(1)).suggestWord(eq("tech"));
    }

    @Test
    @DisplayName("TC-AIC-08: Lỗi - Fail-Fast: Chặn lỗi tại Controller, không gọi Service")
    void testEndpointDelegation_ScoreWriting_FailFast() throws Exception {
        // content quá ngắn → validateWritingContent throw → không vào Service
        ScoreWritingRequest reqDto = new ScoreWritingRequest();
        reqDto.setContent("Short");

        // Kỳ vọng 1: HTTP 400
        mockMvc.perform(post("/api/score-writing")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reqDto)))
                .andExpect(status().isBadRequest());

        // Kỳ vọng 2: scoreWriting() tuyệt đối không được gọi
        verify(aiService, never()).scoreWriting(any());
    }
}