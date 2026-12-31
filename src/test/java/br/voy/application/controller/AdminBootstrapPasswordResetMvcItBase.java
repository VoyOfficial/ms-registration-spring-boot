package br.voy.application.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
abstract class AdminBootstrapPasswordResetMvcItBase extends AdminBootstrapPasswordResetItBase {

    @Autowired MockMvc mockMvc;

    int login(String email, String password, String ip) throws Exception {
        return AdminBootstrapPasswordResetItSupport.login(mockMvc, email, password, ip);
    }
}
