package com.xiaoyi.yanxuan.account;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class MailDelivery {
    private final JavaMailSender sender;
    private final boolean enabled;
    private final String from,username,password;
    public MailDelivery(org.springframework.beans.factory.ObjectProvider<JavaMailSender> senders,@Value("${app.mail.enabled:false}") boolean enabled,
            @Value("${app.mail.from:}") String from,@Value("${spring.mail.username:}") String username,
            @Value("${spring.mail.password:}") String password) {
        this.sender=senders.getIfAvailable(org.springframework.mail.javamail.JavaMailSenderImpl::new);this.enabled=enabled;this.from=from;this.username=username;this.password=password;
    }
    public boolean ready() { return enabled&&!username.isBlank()&&!password.isBlank()&&!from.isBlank(); }
    public String senderAddress() { return from; }
    public void sendTest() {
        if(!ready()) throw new com.xiaoyi.yanxuan.common.BusinessException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,"邮件配置尚未就绪。");
        SimpleMailMessage message=new SimpleMailMessage();
        message.setFrom("小怡研选 <"+from+">");message.setTo(from);
        message.setSubject("小怡研选｜网站邮件服务测试");
        message.setText("这封测试邮件由小怡研选后端发送。收到本邮件说明网站邮件发送配置可用。\n\n此邮件不包含密码或重置链接，无需回复。");
        try { sender.send(message); }
        catch(org.springframework.mail.MailException error) {
            throw new com.xiaoyi.yanxuan.common.BusinessException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,"测试邮件发送失败，请检查邮箱服务、网络及授权码配置。");
        }
    }
    public void sendCode(String target,String purpose,String code) {
        if(!ready())throw new IllegalStateException("邮件服务未配置");
        String action=purpose.equals("RESET")?"重置密码":"验证邮箱";
        SimpleMailMessage message=new SimpleMailMessage();
        message.setFrom("小怡研选 <"+from+">");message.setTo(target);message.setSubject("小怡研选｜"+action+"验证码");
        message.setText("你好！\n\n你申请了"+action+"，六位验证码为：\n\n"+code
                +"\n\n验证码10分钟有效，只能使用一次。重新发送后请使用最新验证码。\n"
                +"请回到小怡研选网页填写，不需要点击邮件链接。\n"
                +"若不是你本人操作，请忽略此邮件。请勿向他人提供验证码或密码。\n");
        sender.send(message);
    }
}
