package com.campusloop.content.dto;

import com.campusloop.common.util.TimeUtils;
import com.campusloop.content.entity.Announcement;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AnnouncementDtos {

    private AnnouncementDtos() {
    }

    public record AnnouncementSaveReq(
            @NotBlank(message = "标题不能为空")
            @Size(max = 100, message = "标题不能超过100个字符")
            String title,
            @Size(max = 300, message = "摘要不能超过300个字符")
            String summary,
            @NotBlank(message = "正文不能为空")
            @Size(max = 5000, message = "正文不能超过5000个字符")
            String content,
            @Pattern(regexp = "ANNOUNCEMENT|NEWS", message = "类型只能为 ANNOUNCEMENT 或 NEWS")
            String type) {
    }

    public record AnnouncementSummaryVO(String id, String title, String summary, String type, String publishedAt) {

        public static AnnouncementSummaryVO from(Announcement announcement) {
            return new AnnouncementSummaryVO(
                    String.valueOf(announcement.getId()),
                    announcement.getTitle(),
                    announcement.getSummary(),
                    announcement.getType(),
                    TimeUtils.format(announcement.getPublishedAt()));
        }
    }

    public record AnnouncementDetailVO(String id, String title, String summary, String content, String type,
                                       String status, String publishedAt, String createdAt, String updatedAt) {

        public static AnnouncementDetailVO from(Announcement announcement) {
            return new AnnouncementDetailVO(
                    String.valueOf(announcement.getId()),
                    announcement.getTitle(),
                    announcement.getSummary(),
                    announcement.getContent(),
                    announcement.getType(),
                    announcement.getStatus(),
                    TimeUtils.format(announcement.getPublishedAt()),
                    TimeUtils.format(announcement.getCreatedAt()),
                    TimeUtils.format(announcement.getUpdatedAt()));
        }
    }
}
