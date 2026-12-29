package com.loanworkflow.document;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

abstract class AbstractMvcTest {

    @Autowired
    protected MockMvc mvc;
}
