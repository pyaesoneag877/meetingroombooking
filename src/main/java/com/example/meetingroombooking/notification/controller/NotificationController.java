package com.example.meetingroombooking.notification.controller;

import com.example.meetingroombooking.common.dto.ApiResult;
import com.example.meetingroombooking.common.dto.PageResponse;
import com.example.meetingroombooking.notification.dto.NotificationResponse;
import com.example.meetingroombooking.notification.dto.UnreadCountResponse;
import com.example.meetingroombooking.notification.dto.UpdatedCountResponse;
import com.example.meetingroombooking.notification.service.NotificationQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationQueryService queryService;

    @GetMapping
    public ApiResult<PageResponse<NotificationResponse>> list(
            @RequestParam(name = "unread", defaultValue = "false") boolean unread,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResult.ok(PageResponse.from(queryService.list(unread, pageable)));
    }

    @GetMapping("/unread-count")
    public ApiResult<UnreadCountResponse> unreadCount() {
        return ApiResult.ok(new UnreadCountResponse(queryService.unreadCount()));
    }

    @PostMapping("/{id}/read")
    public ApiResult<NotificationResponse> markRead(@PathVariable UUID id) {
        return ApiResult.ok(queryService.markRead(id));
    }

    @PostMapping("/read-all")
    public ApiResult<UpdatedCountResponse> markAllRead() {
        return ApiResult.ok(new UpdatedCountResponse(queryService.markAllRead()));
    }
}