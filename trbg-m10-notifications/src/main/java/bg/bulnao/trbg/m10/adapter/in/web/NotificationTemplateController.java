package bg.bulnao.trbg.m10.adapter.in.web;

import bg.bulnao.trbg.m08.adapter.in.security.CurrentActor;
import bg.bulnao.trbg.m10.domain.NotificationTemplate;
import bg.bulnao.trbg.m10.port.in.ManageNotificationTemplates;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Редакция на шаблоните на съобщенията — само ADMINISTRATOR (виж SecurityConfig). */
@RestController
@RequestMapping("/api/v1/notification-templates")
class NotificationTemplateController {

    private final ManageNotificationTemplates manageNotificationTemplates;

    NotificationTemplateController(ManageNotificationTemplates manageNotificationTemplates) {
        this.manageNotificationTemplates = manageNotificationTemplates;
    }

    @GetMapping
    List<TemplateResponse> findAll() {
        return manageNotificationTemplates.findAll().stream().map(TemplateResponse::of).toList();
    }

    @PutMapping("/{code}")
    TemplateResponse update(@PathVariable String code, @RequestBody UpdateTemplateRequest request) {
        NotificationTemplate template = manageNotificationTemplates.update(
                code, request.subjectTemplate(), request.bodyTemplate(), CurrentActor.require());
        return TemplateResponse.of(template);
    }

    @GetMapping("/{code}")
    ResponseEntity<TemplateResponse> findByCode(@PathVariable String code) {
        return manageNotificationTemplates.findByCode(code).map(TemplateResponse::of).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    record UpdateTemplateRequest(String subjectTemplate, String bodyTemplate) {
    }

    record TemplateResponse(String code, int version, String subjectTemplate, String bodyTemplate,
                            String description, List<String> allowedParams) {
        static TemplateResponse of(NotificationTemplate t) {
            return new TemplateResponse(t.code(), t.version(), t.subjectTemplate(), t.bodyTemplate(),
                    t.description().orElse(null), t.allowedParams());
        }
    }
}
