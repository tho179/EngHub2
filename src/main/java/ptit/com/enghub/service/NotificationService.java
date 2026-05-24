package ptit.com.enghub.service;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import ptit.com.enghub.dto.request.NotificationRequest;
import ptit.com.enghub.entity.Notification;
import ptit.com.enghub.entity.User;
import ptit.com.enghub.repository.NotificationRepository;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional // khi tương tác với repository tự động kiểm tra lỗi, nêếu có lỗi sự tự rollback -> nhưng không ném lỗi nên không biết lôi là gì
public class NotificationService {

    private final NotificationRepository repository;
    private final UserService userService;
    private final SimpMessagingTemplate messagingTemplate;

    public Notification create(NotificationRequest req) {

        Notification n = new Notification();
        n.setId(UUID.randomUUID());
        n.setUserId(req.getUserId());
        n.setType(req.getType());
        n.setTitle(req.getTitle());
        n.setContent(req.getContent());
        n.setCreatedAt(Instant.now());
        n.setRead(false);

        repository.save(n);
        messagingTemplate.convertAndSend(
                "/topic/notifications/" + req.getUserId(), n
        );
        return n;
    }

    public Page<Notification> listForUser(Pageable pageable) {
        User user = userService.getCurrentUser();
        return repository.findByUserIdOrderByCreatedAtDesc(user.getId().toString(), pageable);
    }

    public void markAsRead(UUID id) {
        repository.findById(id).ifPresent(n -> { //đọc dữ liệu lên
            n.setRead(true); // set thay đổi trạng thái
            n.setReadAt(Instant.now());
            repository.save(n); // ghi xuống db
        });
    } // không có cơ chế locking, khi có 2 hoặc nhiều request truyền vào có thể cùng ghi đè -> gây lỗi -> khai báo @Lock cho findById
    // không có tb lỗi rõ ràng: truyền 1 UUID không ton tai thì hàm sẽ không thực hiện. API ở controller van tra về status 200
    public void markAsReadAll() {
        User user = userService.getCurrentUser();
        repository.markAllAsRead(
                user.getId().toString(),
                Instant.now()
        );
    }

    public long countUnread() {
        User user = userService.getCurrentUser();
        return repository.countByUserIdAndIsReadFalse(user.getId().toString());
    }
}

