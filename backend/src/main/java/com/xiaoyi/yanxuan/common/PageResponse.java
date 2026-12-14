package com.xiaoyi.yanxuan.common;

import com.baomidou.mybatisplus.core.metadata.IPage;
import java.util.List;

public record PageResponse<T>(List<T> records, long total, long page, long size, long pages) {
    public static <T> PageResponse<T> from(IPage<T> source) {
        return new PageResponse<>(source.getRecords(), source.getTotal(), source.getCurrent(), source.getSize(), source.getPages());
    }
}
