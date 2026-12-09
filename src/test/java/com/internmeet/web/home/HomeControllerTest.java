package com.internmeet.web.home;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

class HomeControllerTest {

    @Test
    void homeReturnsIndexViewWithAppName() {
        ExtendedModelMap model = new ExtendedModelMap();

        String view = new HomeController().home(model);

        assertThat(view).isEqualTo("index");
        assertThat(model.getAttribute("appName")).isEqualTo("InternMeet");
    }
}
