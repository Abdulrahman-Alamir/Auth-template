package com.abdo.log.Registration;

import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "api/v1/registration")
@AllArgsConstructor
public class RegistrationControler {

    private RegistrationService registrationService;
   @PostMapping
    public String reqister(@RequestBody RegistrationRequest request){
        return registrationService.register(request);
    }
}
