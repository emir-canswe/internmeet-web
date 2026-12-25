package com.internmeet.web.api;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.internmeet.web.api.ApiModels.ListingResponse;
import com.internmeet.web.api.ApiModels.RegisterRequest;
import com.internmeet.web.api.ApiModels.UserResponse;
import com.internmeet.web.listing.ListingFilter;
import com.internmeet.web.listing.ListingService;
import com.internmeet.web.security.AppUserDetails;
import com.internmeet.web.user.UserService;

/** Kayıt, oturum bilgisi ve misafirlerin de görebildiği ilanlar. */
@RestController
@RequestMapping("/api")
public class PublicController {

    private final UserService userService;
    private final ListingService listingService;

    public PublicController(UserService userService, ListingService listingService) {
        this.userService = userService;
        this.listingService = listingService;
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest req) {
        return UserResponse.from(userService.register(req.email(), req.fullName(), req.password(), req.role()));
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal AppUserDetails me) {
        return UserResponse.from(userService.getById(me.id()));
    }

    /** Yayındaki ilanlar. İsteğe bağlı filtreler: ?q=kelime&city=İzmir&openOnly=true */
    @GetMapping("/listings")
    public List<ListingResponse> listings(@RequestParam(required = false) String q,
            @RequestParam(required = false) String city, @RequestParam(defaultValue = "false") boolean openOnly) {
        return listingService.search(new ListingFilter(q, city, openOnly)).stream().map(ListingResponse::from).toList();
    }

    @GetMapping("/listings/{id}")
    public ListingResponse listing(@PathVariable Long id) {
        return ListingResponse.from(listingService.getPublished(id));
    }
}
