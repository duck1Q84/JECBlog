package jp.ac.jec.jecblog.dto;

public record LoginResponse(String accessToken, String tokenType, LoginUserResponse user) {
    @Override
    public String toString() {
        return "LoginResponse[redacted]";
    }
}
