package com.xiaoyi.yanxuan.favorite;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xiaoyi.yanxuan.admission.AdmissionService;
import com.xiaoyi.yanxuan.admission.entity.AdmissionOffering;
import com.xiaoyi.yanxuan.admission.mapper.AdmissionOfferingMapper;
import com.xiaoyi.yanxuan.favorite.entity.Favorite;
import com.xiaoyi.yanxuan.favorite.mapper.FavoriteMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FavoriteService {
    private final FavoriteMapper favoriteMapper;
    private final AdmissionOfferingMapper offeringMapper;
    private final AdmissionService admissionService;

    public FavoriteService(FavoriteMapper favoriteMapper, AdmissionOfferingMapper offeringMapper,
                           AdmissionService admissionService) {
        this.favoriteMapper = favoriteMapper;
        this.offeringMapper = offeringMapper;
        this.admissionService = admissionService;
    }

    public List<AdmissionOffering> list(Long userId) {
        List<Long> ids = favoriteMapper.selectList(new LambdaQueryWrapper<Favorite>()
                        .eq(Favorite::getUserId, userId)
                        .orderByDesc(Favorite::getCreatedAt))
                .stream().map(Favorite::getOfferingId).toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        return offeringMapper.selectBatchIds(ids);
    }

    @Transactional
    public void add(Long userId, Long offeringId) {
        admissionService.require(offeringId);
        long exists = favoriteMapper.selectCount(new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getUserId, userId)
                .eq(Favorite::getOfferingId, offeringId));
        if (exists > 0) {
            return;
        }
        Favorite favorite = new Favorite();
        favorite.setUserId(userId);
        favorite.setOfferingId(offeringId);
        favorite.setCreatedAt(LocalDateTime.now());
        favoriteMapper.insert(favorite);
    }

    public void remove(Long userId, Long offeringId) {
        favoriteMapper.delete(new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getUserId, userId)
                .eq(Favorite::getOfferingId, offeringId));
    }
}
