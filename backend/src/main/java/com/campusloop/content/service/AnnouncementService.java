package com.campusloop.content.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campusloop.common.api.PageQuery;
import com.campusloop.common.api.PageResult;
import com.campusloop.common.exception.BusinessException;
import com.campusloop.common.util.TimeUtils;
import com.campusloop.content.dto.AnnouncementDtos.AnnouncementDetailVO;
import com.campusloop.content.dto.AnnouncementDtos.AnnouncementSaveReq;
import com.campusloop.content.dto.AnnouncementDtos.AnnouncementSummaryVO;
import com.campusloop.content.entity.Announcement;
import com.campusloop.content.mapper.AnnouncementMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Set;

/**
 * 公告/新闻业务。公开端只读 PUBLISHED；管理员端可创建、编辑、发布、下架。
 */
@Service
@Transactional(readOnly = true)
public class AnnouncementService {

    private static final Set<String> TYPES = Set.of("ANNOUNCEMENT", "NEWS");
    private static final Set<String> STATUSES = Set.of("DRAFT", "PUBLISHED");

    private final AnnouncementMapper announcementMapper;

    public AnnouncementService(AnnouncementMapper announcementMapper) {
        this.announcementMapper = announcementMapper;
    }

    public PageResult<AnnouncementSummaryVO> pagePublished(String type, Integer page, Integer pageSize) {
        PageQuery query = PageQuery.of(page, pageSize);
        String typeFilter = requireKnown(normalizeFilter(type), TYPES, "公告类型只能为 ANNOUNCEMENT 或 NEWS");
        LambdaQueryWrapper<Announcement> wrapper = new LambdaQueryWrapper<Announcement>()
                .eq(Announcement::getStatus, "PUBLISHED");
        if (typeFilter != null) {
            wrapper.eq(Announcement::getType, typeFilter);
        }
        wrapper.orderByDesc(Announcement::getPublishedAt).orderByDesc(Announcement::getId);
        Page<Announcement> result = announcementMapper.selectPage(new Page<>(query.page(), query.pageSize()), wrapper);
        return PageResult.of(result.getRecords().stream().map(AnnouncementSummaryVO::from).toList(),
                result.getTotal(), query.page(), query.pageSize());
    }

    public AnnouncementDetailVO getPublished(Long id) {
        Announcement announcement = id == null ? null : announcementMapper.selectById(id);
        if (announcement == null || !"PUBLISHED".equals(announcement.getStatus())) {
            throw BusinessException.notFound("公告不存在");
        }
        return AnnouncementDetailVO.from(announcement);
    }

    public PageResult<AnnouncementDetailVO> pageAdmin(String status, Integer page, Integer pageSize) {
        PageQuery query = PageQuery.of(page, pageSize);
        String statusFilter = requireKnown(normalizeFilter(status), STATUSES, "公告状态只能为 DRAFT 或 PUBLISHED");
        LambdaQueryWrapper<Announcement> wrapper = new LambdaQueryWrapper<>();
        if (statusFilter != null) {
            wrapper.eq(Announcement::getStatus, statusFilter);
        }
        wrapper.orderByDesc(Announcement::getUpdatedAt).orderByDesc(Announcement::getId);
        Page<Announcement> result = announcementMapper.selectPage(new Page<>(query.page(), query.pageSize()), wrapper);
        return PageResult.of(result.getRecords().stream().map(AnnouncementDetailVO::from).toList(),
                result.getTotal(), query.page(), query.pageSize());
    }

    @Transactional
    public AnnouncementDetailVO create(AnnouncementSaveReq request, Long authorId) {
        if (authorId == null) {
            throw BusinessException.unauthorized("请先登录");
        }
        String type = requireKnown(normalizeFilter(request.type()), TYPES, "公告类型只能为 ANNOUNCEMENT 或 NEWS");
        LocalDateTime now = TimeUtils.now();
        Announcement announcement = new Announcement();
        applyEditableFields(announcement, request, type == null ? "ANNOUNCEMENT" : type);
        announcement.setStatus("DRAFT");
        announcement.setAuthorId(authorId);
        announcement.setCreatedAt(now);
        announcement.setUpdatedAt(now);
        announcementMapper.insert(announcement);
        return AnnouncementDetailVO.from(announcement);
    }

    @Transactional
    public AnnouncementDetailVO update(Long id, AnnouncementSaveReq request) {
        Announcement announcement = requireById(id);
        String type = requireKnown(normalizeFilter(request.type()), TYPES, "公告类型只能为 ANNOUNCEMENT 或 NEWS");
        applyEditableFields(announcement, request, type == null ? announcement.getType() : type);
        announcement.setUpdatedAt(TimeUtils.now());
        announcementMapper.updateById(announcement);
        return AnnouncementDetailVO.from(announcement);
    }

    @Transactional
    public AnnouncementDetailVO publish(Long id) {
        LocalDateTime now = TimeUtils.now();
        int rows = announcementMapper.update(null, new LambdaUpdateWrapper<Announcement>()
                .eq(Announcement::getId, id)
                .eq(Announcement::getStatus, "DRAFT")
                .set(Announcement::getStatus, "PUBLISHED")
                .set(Announcement::getPublishedAt, now)
                .set(Announcement::getUpdatedAt, now));
        if (rows == 0) {
            throw statusConflict(id, "仅草稿状态公告可发布");
        }
        return AnnouncementDetailVO.from(requireById(id));
    }

    @Transactional
    public AnnouncementDetailVO unpublish(Long id) {
        int rows = announcementMapper.update(null, new LambdaUpdateWrapper<Announcement>()
                .eq(Announcement::getId, id)
                .eq(Announcement::getStatus, "PUBLISHED")
                .set(Announcement::getStatus, "DRAFT")
                .set(Announcement::getUpdatedAt, TimeUtils.now()));
        if (rows == 0) {
            throw statusConflict(id, "仅已发布公告可下架");
        }
        return AnnouncementDetailVO.from(requireById(id));
    }

    private Announcement requireById(Long id) {
        Announcement announcement = id == null ? null : announcementMapper.selectById(id);
        if (announcement == null) {
            throw BusinessException.notFound("公告不存在");
        }
        return announcement;
    }

    private BusinessException statusConflict(Long id, String message) {
        // 条件更新未命中：不存在返回 404，状态不符返回 409。
        Announcement existing = id == null ? null : announcementMapper.selectById(id);
        return existing == null ? BusinessException.notFound("公告不存在") : BusinessException.conflict(message);
    }

    private void applyEditableFields(Announcement announcement, AnnouncementSaveReq request, String type) {
        String title = request.title().trim();
        String content = request.content().trim();
        String summary = trimToNull(request.summary());
        if (summary != null && summary.length() > 300) {
            throw BusinessException.badRequest("摘要不能超过300个字符");
        }
        announcement.setTitle(title);
        announcement.setSummary(summary);
        announcement.setContent(content);
        announcement.setType(type);
    }

    private String requireKnown(String value, Set<String> allowed, String message) {
        if (value == null) {
            return null;
        }
        if (!allowed.contains(value)) {
            throw BusinessException.badRequest(message);
        }
        return value;
    }

    private String normalizeFilter(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed.toUpperCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
