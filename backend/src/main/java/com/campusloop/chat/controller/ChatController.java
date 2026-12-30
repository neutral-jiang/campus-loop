package com.campusloop.chat.controller;

import com.campusloop.chat.dto.ConversationCreateRequest;
import com.campusloop.chat.dto.MessageCreateRequest;
import com.campusloop.chat.service.ChatService;
import com.campusloop.chat.vo.ConversationView;
import com.campusloop.chat.vo.MessageView;
import com.campusloop.chat.vo.UnreadCountView;
import com.campusloop.common.api.ApiResponse;
import com.campusloop.common.api.PageResult;
import com.campusloop.security.CurrentUser;
import com.campusloop.security.LoginUser;
import com.campusloop.security.RequireRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "站内信", description = "买家与商品所属商家的会话和消息")
@RestController
@RequestMapping("/api/v1/conversations")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @RequireRole("USER")
    @Operation(summary = "从商品发起或复用会话；仅普通用户")
    @PostMapping
    public ApiResponse<ConversationView> create(@CurrentUser LoginUser user,
                                                @Valid @RequestBody ConversationCreateRequest request) {
        return ApiResponse.ok(chatService.createConversation(user.id(), user.role(), request));
    }

    @RequireRole({"USER", "MERCHANT"})
    @Operation(summary = "当前用户参与的会话分页")
    @GetMapping
    public ApiResponse<PageResult<ConversationView>> list(@CurrentUser LoginUser user,
                                                          @RequestParam(required = false) Integer page,
                                                          @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.ok(chatService.listConversations(user.id(), user.role(), page, pageSize));
    }

    @RequireRole({"USER", "MERCHANT"})
    @Operation(summary = "当前用户的会话详情；非参与者 403")
    @GetMapping("/{id}")
    public ApiResponse<ConversationView> detail(@CurrentUser LoginUser user, @PathVariable Long id) {
        return ApiResponse.ok(chatService.getConversation(user.id(), user.role(), id));
    }

    @RequireRole({"USER", "MERCHANT"})
    @Operation(summary = "会话消息分页；最新在首页")
    @GetMapping("/{id}/messages")
    public ApiResponse<PageResult<MessageView>> messages(@CurrentUser LoginUser user,
                                                         @PathVariable Long id,
                                                         @RequestParam(required = false) Integer page,
                                                         @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.ok(chatService.listMessages(user.id(), user.role(), id, page, pageSize));
    }

    @RequireRole({"USER", "MERCHANT"})
    @Operation(summary = "发送消息；仅会话参与者")
    @PostMapping("/{id}/messages")
    public ApiResponse<MessageView> send(@CurrentUser LoginUser user,
                                         @PathVariable Long id,
                                         @Valid @RequestBody MessageCreateRequest request) {
        return ApiResponse.ok(chatService.sendMessage(user.id(), user.role(), id, request));
    }

    @RequireRole({"USER", "MERCHANT"})
    @Operation(summary = "把发给当前用户的消息置为已读")
    @PostMapping("/{id}/read")
    public ApiResponse<UnreadCountView> read(@CurrentUser LoginUser user, @PathVariable Long id) {
        return ApiResponse.ok(chatService.markRead(user.id(), user.role(), id));
    }
}
