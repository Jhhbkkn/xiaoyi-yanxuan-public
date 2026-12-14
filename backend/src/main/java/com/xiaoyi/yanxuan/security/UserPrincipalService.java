package com.xiaoyi.yanxuan.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xiaoyi.yanxuan.user.entity.User;
import com.xiaoyi.yanxuan.user.mapper.UserMapper;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class UserPrincipalService implements UserDetailsService {
    private final UserMapper userMapper;

    public UserPrincipalService(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public UserDetails loadUserByUsername(String identity) throws UsernameNotFoundException {
        User user = userMapper.selectOne(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, identity)
                .or()
                .eq(User::getEmail, identity)
                .or()
                .eq(User::getPhone, identity));
        if (user == null) {
            throw new UsernameNotFoundException("用户不存在");
        }
        return toPrincipal(user);
    }

    public UserPrincipal loadById(Long id) {
        if (id == null) {
            throw new UsernameNotFoundException("用户不存在");
        }
        User user = userMapper.selectById(id);
        if (user == null) {
            throw new UsernameNotFoundException("用户不存在");
        }
        return toPrincipal(user);
    }

    private UserPrincipal toPrincipal(User user) {
        return new UserPrincipal(
                user.getId(),
                user.getUsername(),
                user.getPasswordHash(),
                user.getEmail(),
                user.getDisplayName(),
                Boolean.TRUE.equals(user.getEnabled()),
                userMapper.selectRoleCodes(user.getId()),
                user.getAuthVersion() == null ? 0 : user.getAuthVersion());
    }
}
