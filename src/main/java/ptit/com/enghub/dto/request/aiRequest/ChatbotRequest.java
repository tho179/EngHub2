package ptit.com.enghub.dto.request.aiRequest;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import ptit.com.enghub.enums.ChatMode;

@Data
@Setter
@RequiredArgsConstructor
public class ChatbotRequest {
    private String message;
    private ChatMode mode;
}
