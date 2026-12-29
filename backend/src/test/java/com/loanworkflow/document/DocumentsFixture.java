package com.loanworkflow.document;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

/** Gives a loan all the documents it needs, accepted, so a test can go on to the next step. */
public final class DocumentsFixture {

    public static final byte[] PDF = "%PDF-1.4 test".getBytes();

    private DocumentsFixture() {
    }

    public static void acceptAll(MockMvc mvc, String loanPath) throws Exception {
        String loan = mvc.perform(get(loanPath).with(user("olga").roles("OFFICER"))).andReturn().getResponse()
                .getContentAsString();
        String applicant = group(loan, "\"applicant\":\"([^\"]+)\"");
        String list = mvc.perform(get(loanPath + "/files").with(user("olga").roles("OFFICER"))).andReturn()
                .getResponse().getContentAsString();
        Matcher types = Pattern.compile("\"type\":\"([A-Z_]+)\"").matcher(list);
        while (types.find()) {
            String type = types.group(1);
            String after = mvc.perform(multipart(loanPath + "/files").file(new MockMultipartFile("file", "d.pdf",
                            "application/pdf", PDF)).param("type", type).with(user(applicant).roles("APPLICANT")))
                    .andReturn().getResponse().getContentAsString();
            Matcher id = Pattern.compile("\"type\":\"" + type + "\",\"file\":\\{\"id\":\"([^\"]+)\"").matcher(after);
            if (!id.find()) {
                throw new IllegalStateException("upload failed: " + after);
            }
            mvc.perform(post(loanPath + "/files/" + id.group(1) + "/accept").with(user("olga").roles("OFFICER"))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"expiryDate\":\"2099-01-01\"}"));
        }
    }

    private static String group(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        if (!m.find()) {
            throw new IllegalStateException("not found: " + regex + " in " + text);
        }
        return m.group(1);
    }
}
