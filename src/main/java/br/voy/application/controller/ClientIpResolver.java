package br.voy.application.controller;

import java.net.InetAddress;
import java.net.UnknownHostException;
import javax.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

@Component
public class ClientIpResolver {

    static final String CF_CONNECTING_IP = "CF-Connecting-IP";

    public String resolve(HttpServletRequest request) {
        String cloudflareIp = request.getHeader(CF_CONNECTING_IP);
        if (cloudflareIp != null) {
            String candidate = cloudflareIp.trim();
            if (isIpLiteral(candidate)) {
                return candidate;
            }
        }
        String remoteAddr = request.getRemoteAddr();
        return remoteAddr == null ? "" : remoteAddr;
    }

    static boolean isIpLiteral(String value) {
        if (value == null || value.isEmpty() || value.length() > 45) {
            return false;
        }
        if (value.indexOf(',') >= 0 || value.indexOf(' ') >= 0 || value.indexOf('%') >= 0) {
            return false;
        }
        if (value.indexOf(':') >= 0) {
            return isIpv6Literal(value);
        }
        return isIpv4Literal(value);
    }

    private static boolean isIpv6Literal(String value) {
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            boolean allowed =
                    (ch >= '0' && ch <= '9')
                            || (ch >= 'a' && ch <= 'f')
                            || (ch >= 'A' && ch <= 'F')
                            || ch == ':'
                            || ch == '.';
            if (!allowed) {
                return false;
            }
        }
        try {
            InetAddress.getByName(value);
            return true;
        } catch (UnknownHostException ex) {
            return false;
        }
    }

    private static boolean isIpv4Literal(String value) {
        String[] parts = value.split("\\.", -1);
        if (parts.length != 4) {
            return false;
        }
        for (String part : parts) {
            if (part.isEmpty() || part.length() > 3) {
                return false;
            }
            int octet = 0;
            for (int i = 0; i < part.length(); i++) {
                char digit = part.charAt(i);
                if (digit < '0' || digit > '9') {
                    return false;
                }
                octet = octet * 10 + (digit - '0');
            }
            if (octet > 255) {
                return false;
            }
        }
        return true;
    }
}
