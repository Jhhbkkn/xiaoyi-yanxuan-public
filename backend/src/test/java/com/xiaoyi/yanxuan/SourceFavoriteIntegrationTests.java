package com.xiaoyi.yanxuan;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SourceFavoriteIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    private static final String BASE = "/api/favorites/source";
    @BeforeEach void fixtures() {
        jdbc.update("INSERT INTO source_school_record(school_name,original_json) VALUES('收藏测试大学','{}')");
        jdbc.update("INSERT INTO source_college_record(school_name,college_name) VALUES('收藏测试大学','甲学院'),('收藏测试大学','乙学院')");
        jdbc.update("INSERT INTO source_major_record(record_key,school_name,college_name,major_name) VALUES('FAV-A','收藏测试大学','甲学院','计算机技术'),('FAV-B','收藏测试大学','乙学院','计算机技术')");
    }
    @Test void anonymousCannotReadOrModify() throws Exception {
        mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        for (String type : new String[]{"schools", "majors"}) {
            mvc.perform(put(BASE + "/" + type).param("school", "收藏测试大学").param("recordId", "FAV-A")).andExpect(status().isUnauthorized());
            mvc.perform(delete(BASE + "/" + type).param("school", "收藏测试大学").param("recordId", "FAV-A")).andExpect(status().isUnauthorized());
        }
    }
    @Test void independentLoginsShareFavoritesWhileAccountsRemainIsolated() throws Exception {
        String identity = "favorites-" + System.nanoTime() + "@test.example";
        String a = register(identity), b = register("other-" + identity);
        change(a,"schools",null,true).andExpect(status().isOk());
        change(a,"schools",null,true).andExpect(jsonPath("$.data.schools.length()",is(1)));
        change(a,"majors","FAV-A",true).andExpect(status().isOk());
        change(a,"majors","FAV-B",true).andExpect(jsonPath("$.data.majors.length()",is(2)));
        change(a,"majors","FAV-A",true).andExpect(jsonPath("$.data.majors.length()",is(2)));
        assertEquals(read(a),read(login(identity)));
        assertEquals(0,read(b).path("schools").size());
        change(b,"majors","FAV-A",false).andExpect(status().isOk());
        change(b,"schools",null,false).andExpect(status().isOk());
        assertEquals(2,read(a).path("majors").size());
        request(put(BASE+"/schools").param("school","收藏测试大学").param("userId","99999"),b).andExpect(status().isOk());
        assertEquals(1,read(b).path("schools").size());
        change(a,"majors","FAV-A",false).andExpect(jsonPath("$.data.majors.length()",is(1)));
        change(a,"majors","FAV-A",false).andExpect(status().isOk());
        change(a,"schools",null,false).andExpect(jsonPath("$.data.schools.length()",is(0)));
        assertEquals(1,read(b).path("schools").size());
    }
    @Test void validatesTargetsAndKeepsFavoritesThroughSourceReimports() throws Exception {
        String token=register("validation-"+System.nanoTime()+"@test.example");
        request(put(BASE+"/schools").param("school","不存在"),token).andExpect(status().isNotFound());
        request(put(BASE+"/schools").param("school"," "),token).andExpect(status().isBadRequest());
        request(put(BASE+"/schools").param("school","长".repeat(101)),token).andExpect(status().isBadRequest());
        request(put(BASE+"/majors").param("school","其他大学").param("recordId","FAV-A"),token).andExpect(status().isNotFound());
        request(put(BASE+"/majors").param("school","收藏测试大学"),token).andExpect(status().isBadRequest());
        change(token,"majors","missing",true).andExpect(status().isNotFound());
        assertTrue(read(token).path("majors").isEmpty());
        change(token,"majors","FAV-A",true).andExpect(status().isOk());
        jdbc.update("UPDATE source_major_record SET major_name='新专业名称' WHERE record_key='FAV-A'");
        assertEquals("新专业名称",read(token).path("majors").get(0).path("name").asText());
        jdbc.update("DELETE FROM source_major_record WHERE record_key='FAV-A'");
        assertFalse(read(token).path("majors").get(0).path("available").asBoolean());
        jdbc.update("INSERT INTO source_major_record(record_key,school_name,college_name,major_name) VALUES('FAV-A','收藏测试大学','甲学院','恢复资料')");
        assertEquals("恢复资料",read(token).path("majors").get(0).path("name").asText());
        jdbc.update("DELETE FROM source_major_record WHERE record_key='FAV-A'");
        change(token,"majors","FAV-A",false).andExpect(jsonPath("$.data.majors.length()",is(0)));
    }
    @Test @Transactional(propagation=Propagation.NOT_SUPPORTED)
    void concurrentDevicesAddingTheSameFavoriteAreIdempotent() throws Exception {
        String identity="concurrent-favorite-"+System.nanoTime()+"@test.example",token=register(identity);
        var pool=Executors.newFixedThreadPool(2);
        try {
            CountDownLatch start=new CountDownLatch(1);
            var a=pool.submit(()->{start.await();return change(token,"majors","FAV-A",true).andReturn().getResponse().getStatus();});
            var b=pool.submit(()->{start.await();return change(token,"majors","FAV-A",true).andReturn().getResponse().getStatus();});
            start.countDown();
            assertEquals(200,a.get(15,TimeUnit.SECONDS)); assertEquals(200,b.get(15,TimeUnit.SECONDS));
            assertEquals(1,read(token).path("majors").size());
        } finally {
            pool.shutdownNow();
            jdbc.update("DELETE FROM app_user WHERE email=?",identity);
            jdbc.update("DELETE FROM source_major_record WHERE school_name='收藏测试大学'");
            jdbc.update("DELETE FROM source_college_record WHERE school_name='收藏测试大学'");
            jdbc.update("DELETE FROM source_school_record WHERE school_name='收藏测试大学'");
        }
    }
    private ResultActions change(String token,String type,String id,boolean add) throws Exception {
        var req=(add?put(BASE+"/"+type):delete(BASE+"/"+type)).param("school","收藏测试大学");
        if(id!=null)req.param("recordId",id);
        return request(req,token);
    }
    private ResultActions request(MockHttpServletRequestBuilder builder,String token) throws Exception {return mvc.perform(builder.header("Authorization","Bearer "+token));}
    private JsonNode read(String token) throws Exception {return json.readTree(request(get(BASE),token).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");}
    private String register(String identity) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("identity",identity,"password","Study123!")))).andExpect(status().isOk());
        return login(identity);
    }
    private String login(String identity) throws Exception {
        return json.readTree(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("identity",identity,"password","Study123!","role","USER"))))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }
}
