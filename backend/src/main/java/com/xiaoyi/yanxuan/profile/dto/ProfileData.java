package com.xiaoyi.yanxuan.profile.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import java.util.Objects;
import jakarta.validation.constraints.Size;

public record ProfileData(
        @Size(max = 30, message = "昵称最多30个字符") String nickname,
        @Size(max = 80, message = "个性签名最多80个字符") String motto,
        @Pattern(regexp = "|女|男|其他", message = "请选择有效的性别") String gender,
        @Pattern(regexp = "|[0-9]{4}", message = "出生年份应为四位年份或留空") String birthYear,
        @Size(max = 32, message = "头像选项无效") String avatar,
        @Size(max = 32, message = "默认头像选项无效") String fallbackAvatar,
        @Size(max = 100, message = "院校名称最多100个字符") String school,
        @Size(max = 100, message = "专业名称最多100个字符") String major,
        @Pattern(regexp = "|在校生|已毕业|在职", message = "请选择有效的当前身份") String identity,
        @Pattern(regexp = "|专科|本科|硕士研究生|博士研究生|其他", message = "请选择有效的学历层次") String degree,
        @Size(max = 32, message = "本科教育类型无效") String educationType,
        @Pattern(regexp = "|[0-9]{4}", message = "毕业年份应为四位年份或留空") String graduation,
        @Pattern(regexp = "|暂未确定|[0-9]{4}", message = "考研年份无效") String examYear,
        @Pattern(regexp = "|学硕|专硕|学硕/专硕", message = "请选择有效的报考类型") String applyType,
        @Pattern(regexp = "|全日制|非全日制", message = "请选择有效的学习方式") String studyMode,
        @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
        @Size(max = 50, message = "目标专业最多50项") List<@Size(max = 100, message = "每项最多100个字符") String> targetMajor,
        @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
        @Size(max = 50, message = "意向地区最多50项") List<@Size(max = 100, message = "每项最多100个字符") String> targetRegion,
        @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
        @Size(max = 50, message = "目标院校最多50项") List<@Size(max = 100, message = "每项最多100个字符") String> targetSchool) {

    public ProfileData {
        nickname = text(nickname); motto = text(motto); gender = text(gender); birthYear = text(birthYear);
        avatar = text(avatar); fallbackAvatar = text(fallbackAvatar); school = text(school); major = text(major);
        identity = text(identity); degree = text(degree); educationType = text(educationType);
        graduation = text(graduation); examYear = text(examYear); applyType = text(applyType); studyMode = text(studyMode);
        targetMajor = choices(targetMajor); targetRegion = choices(targetRegion); targetSchool = choices(targetSchool);
    }

    private static List<String> choices(List<String> values) {
        return values == null ? List.of() : values.stream().filter(Objects::nonNull)
                .flatMap(value -> List.of(value.split("[、,，;；]")).stream())
                .map(String::strip).filter(value -> !value.isEmpty()).distinct().toList();
    }

    private static String text(String value) { return value == null ? "" : value.strip(); }
}
