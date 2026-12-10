package org.sopt.global.jwt;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.sopt.app.member.entity.Member;
import org.sopt.app.member.entity.Role;
import org.sopt.app.member.repository.MemberRepository;
import org.sopt.global.exception.InvalidTokenException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.List;

// 토큰 검증
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private static final String BEARER_PREFIX = "Bearer ";
    private final JwtProvider jwtProvider;
    private final MemberRepository memberRepository;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String accessToken = resolveToken(request);

        if (accessToken != null) {
            try {
                Long memberId = jwtProvider.getMemberIdFromAccessToken(accessToken);
                Member member = memberRepository.findById(memberId)
                        .filter(found -> !found.isWithdrawn())  // 탈퇴했을 경우
                        .orElseThrow(()-> new InvalidTokenException("유효하지 않은 사용자 입니다."));
                Role role = member.getRole();

                // 인증 완료된 Authentication 생성 후 SecurityContext에 저장
                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(memberId, null, List.of(new SimpleGrantedAuthority(role.authority())));  // principal, credentials, authorities
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (JwtException | InvalidTokenException | IllegalArgumentException e) {
                // 유효하지 않은 토큰이면 인증 정보를 저장하지 않음
                SecurityContextHolder.clearContext();
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED,"유효하지 않거나 만료된 액세스 토큰입니다.");
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    private String resolveToken(HttpServletRequest request) {  // 토큰 추출
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            return header.substring(BEARER_PREFIX.length());
        }
        return null;
    }
}