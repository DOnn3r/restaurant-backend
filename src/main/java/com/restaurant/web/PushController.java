package com.restaurant.web;

import com.restaurant.service.PushService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/push")
@RequiredArgsConstructor
public class PushController {
    private final PushService push;

    @GetMapping("/key")
    public Map<String, String> key() {
        return Map.of("key", push.publicKey());
    }

    @PostMapping("/subscribe")
    public void subscribe(@RequestBody Map<String, String> body, Authentication auth) {
        push.subscribe(body.get("endpoint"), auth.getName());
    }
}
