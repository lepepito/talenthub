package ma.talenthub.identity.web;

import ma.talenthub.identity.CompanyView;
import ma.talenthub.identity.UserView;
import ma.talenthub.identity.domain.AuthService;

record SessionResponse(String accessToken, long expiresInSeconds, UserView user, CompanyView company) {

    static SessionResponse of(AuthService.Session session) {
        return new SessionResponse(session.accessToken(), session.expiresInSeconds(), session.user(), session.company());
    }
}
