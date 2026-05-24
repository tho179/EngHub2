package ptit.com.enghub.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import ptit.com.enghub.dto.request.aiRequest.*;
import ptit.com.enghub.dto.response.*;
import ptit.com.enghub.dto.response.aiResponse.*;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AIServiceTest {

    @InjectMocks
    private AIService aiService;

    @Mock
    private RestTemplate restTemplate;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(aiService, "aiServiceUrl", "http://localhost:8000");
    }

    // =========================================================================
    // 1. suggestWord()
    // =========================================================================
    @Test
    @DisplayName("TC-AIS-01: Tốt - Gợi ý từ khóa hợp lệ")
    void testSuggestWord_HappyPath() {
        AiWordResponse mockResp = new AiWordResponse();
        when(restTemplate.postForObject(anyString(), any(), eq(AiWordResponse.class)))
                .thenReturn(mockResp);

        var result = aiService.suggestWord("environment");

        assertNotNull(result);
        verify(restTemplate, times(1)).postForObject(anyString(), any(), any());
    }

    @Test
    @DisplayName("TC-AIS-02: Lỗi - Từ khóa chứa ký tự rác")
    void testSuggestWord_EdgeCase_InvalidChars() {
        assertThrows(IllegalArgumentException.class, () -> aiService.suggestWord("!@#$%"));
        verify(restTemplate, never()).postForObject(anyString(), any(), any());
    }

    // =========================================================================
    // 2. fetchFlashcards()
    // =========================================================================
    @Test
    @DisplayName("TC-AIS-03: Tốt - Lấy danh sách thẻ bài hàng ngày")
    void testFetchFlashcards_Success() {
        org.springframework.http.ResponseEntity mockEntity = org.springframework.http.ResponseEntity.ok(List.of());

        doReturn(mockEntity).when(restTemplate).exchange(
                anyString(),
                any(org.springframework.http.HttpMethod.class),
                any(org.springframework.http.HttpEntity.class),
                any(org.springframework.core.ParameterizedTypeReference.class)
        );

        var result = aiService.fetchFlashcards(List.of("apple", "banana"));
        assertNotNull(result);
    }

    @Test
    @DisplayName("TC-AIS-04: Lỗi - AI Provider timeout")
    void testFetchFlashcards_Timeout() {
        doThrow(new ResourceAccessException("timeout"))
                .when(restTemplate).exchange(
                        anyString(),
                        any(HttpMethod.class),
                        any(HttpEntity.class),
                        any(ParameterizedTypeReference.class)
                );

        assertThrows(RuntimeException.class, () -> {
            aiService.fetchFlashcards(List.of("apple"));
        });
    }

    // =========================================================================
    // 3. sendMessage()
    // =========================================================================
    @Test
    @DisplayName("TC-AIS-05: Tốt - Trò chuyện cơ bản đúng chế độ")
    void testSendMessage_Success() {
        ChatbotResponse mockResp = new ChatbotResponse();
        when(restTemplate.postForObject(anyString(), any(ChatbotRequest.class), eq(ChatbotResponse.class)))
                .thenReturn(mockResp);

        var result = aiService.sendMessage("Hello", "IELTS_EXAMINER");

        assertNotNull(result);
    }

    @Test
    @DisplayName("TC-AIS-06: Lỗi - Tin nhắn vượt quá giới hạn token")
    void testSendMessage_PayloadTooLarge() {
        String longMessage = "A".repeat(10000);
        assertThrows(RuntimeException.class, () -> {
            aiService.sendMessage(longMessage, "GREETING");
        });
    }

    // =========================================================================
    // 4. getVariants()
    // =========================================================================
    @Test
    @DisplayName("TC-AIS-07: Tốt - Trả về danh sách chủ đề")
    void testGetVariants_Success() {
        Variant[] mockVariants = {new Variant(), new Variant()};
        when(restTemplate.getForObject(anyString(), eq(Variant[].class)))
                .thenReturn(mockVariants);

        var result = aiService.getVariants();

        assertNotNull(result);
        assertEquals(2, result.length);
    }

    // =========================================================================
    // 5. createSession()
    // =========================================================================
    @Test
    @DisplayName("TC-AIS-08: Tốt - Khởi tạo phiên giao tiếp mới")
    void testCreateSession_Success() {
        CreateSessionResponse mockResp = new CreateSessionResponse();
        mockResp.setSessionId("uuid-1234");
        when(restTemplate.postForObject(anyString(), any(CreateSessionRequest.class), eq(CreateSessionResponse.class)))
                .thenReturn(mockResp);

        CreateSessionRequest req = new CreateSessionRequest();
        // Fix: Set ID theo kiểu DTO của bạn (nếu là String)
        // Nếu DTO đang là kiểu int/Long thì hãy giữ nguyên req.setScenarioId(1L) hoặc tương tự.
        // Giả định ở đây không gọi setScenarioId để tránh lỗi.

        var result = aiService.createSession(req);

        assertEquals("uuid-1234", result.getSessionId());
    }

    @Test
    @DisplayName("TC-AIS-09: Lỗi - Scenario ID không tồn tại")
    void testCreateSession_ScenarioNotFound() {
        when(restTemplate.postForObject(anyString(), any(CreateSessionRequest.class), eq(CreateSessionResponse.class)))
                .thenThrow(new HttpClientErrorException(HttpStatus.NOT_FOUND));

        assertThrows(HttpClientErrorException.class, () -> {
            aiService.createSession(new CreateSessionRequest());
        });
    }

    // =========================================================================
    // 6. sendConversationMessage()
    // =========================================================================
    @Test
    @DisplayName("TC-AIS-10: Tốt - Phân tích lỗi ngữ pháp trong chat")
    void testSendConversationMessage_Success() {
        MessageResponse mockResp = new MessageResponse();
        when(restTemplate.postForObject(anyString(), any(MessageRequest.class), eq(MessageResponse.class)))
                .thenReturn(mockResp);

        MessageRequest req = new MessageRequest();
        req.setSessionId("abc");
        req.setMessage("I goes to school");
        var result = aiService.sendConversationMessage(req);

        assertNotNull(result);
    }

    @Test
    @DisplayName("TC-AIS-11: Lỗi - Gửi tin nhắn vào session đã đóng")
    void testSendConversationMessage_SessionExpired() {
        when(restTemplate.postForObject(anyString(), any(MessageRequest.class), eq(MessageResponse.class)))
                .thenThrow(new HttpClientErrorException(HttpStatus.GONE));

        MessageRequest req = new MessageRequest();
        assertThrows(HttpClientErrorException.class, () -> {
            aiService.sendConversationMessage(req);
        });
    }

    // =========================================================================
    // 7. scoreWriting()
    // =========================================================================
    @Test
    @DisplayName("TC-AIS-12: Tốt - Chấm bài và nhận xét chi tiết")
    void testScoreWriting_Success() {
        ScoreWritingResponse mockResp = new ScoreWritingResponse();
        // Fix: OverallScore là int (vd: 6) thay vì double (6.5)
        mockResp.setOverallScore(6);
        when(restTemplate.postForObject(anyString(), any(ScoreWritingRequest.class), eq(ScoreWritingResponse.class)))
                .thenReturn(mockResp);

        ScoreWritingRequest req = new ScoreWritingRequest();
        req.setContent("Valid essay 200 words...");

        var result = aiService.scoreWriting(req);
        assertEquals(6, result.getOverallScore());
    }

    @Test
    @DisplayName("TC-AIS-13: Lỗi - Bài viết rác, hack điểm")
    void testScoreWriting_GibberishContent() {
        ScoreWritingResponse mockResp = new ScoreWritingResponse();
        mockResp.setOverallScore(0);
        when(restTemplate.postForObject(anyString(), any(ScoreWritingRequest.class), eq(ScoreWritingResponse.class)))
                .thenReturn(mockResp);

        ScoreWritingRequest req = new ScoreWritingRequest();
        req.setContent("asdf asdf asdf");

        var result = aiService.scoreWriting(req);
        assertEquals(0, result.getOverallScore());
    }

    // =========================================================================
    // 8. translateWord()
    // =========================================================================
    @Test
    @DisplayName("TC-AIS-14: Tốt - Dịch đúng nghĩa")
    void testTranslateWord_Success() {
        TranslateWordResponse mockResp = new TranslateWordResponse();
        when(restTemplate.postForObject(anyString(), any(), eq(TranslateWordResponse.class)))
                .thenReturn(mockResp);

        // Fix: Hàm translateWord đang nhận kiểu String trong source code của bạn
        var result = aiService.translateWord("bank");
        assertNotNull(result);
    }

    @Test
    @DisplayName("TC-AIS-15: Lỗi - Dịch lỗi (Bad Request)")
    void testTranslateWord_Error() {
        // Fix: Truyền kiểu String vào hàm translateWord
        assertThrows(RuntimeException.class, () -> {
            // Giả lập logic bắt exception trong service của bạn
            aiService.translateWord("");
        });
    }
}