package com.xiaoyi.yanxuan.account;

import com.xiaoyi.yanxuan.common.BusinessException;
import org.springframework.http.HttpStatus;

public final class AccountPassword {
    private AccountPassword() {}
    public static void validate(String password, String... identities) {
        if(password==null) fail();
        int classes=(password.matches(".*[A-Za-z].*")?1:0)+(password.matches(".*[0-9].*")?1:0)+(password.matches(".*[^A-Za-z0-9].*")?1:0);
        if(password.length()<8||password.length()>72||!password.matches("^[!-~]+$")||classes<2) fail();
        for(String identity:identities) if(identity!=null&&password.equalsIgnoreCase(identity)) fail();
    }
    private static void fail() { throw new BusinessException(HttpStatus.BAD_REQUEST,"密码需为8–72位非空格字符，至少包含字母、数字、标点中的两类，且不能与账号相同"); }
}
