package com.newstrust.domain.guardrail;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Guarda de entrada (inspirada no CesucaCode e MalhaAI):
 * 1) Detecta padroes de prompt injection / tentativa de manipulacao do score em
 *    textos submetidos (registra flags de auditoria sem bloquear noticias legitimas
 *    sobre seguranca de IA, e orienta o pipeline a proteger o calculo contra desvios).
 * 2) Valida URLs contra SSRF e esquemas inseguros (bloqueia localhost, IPs privados,
 *    link-local, credenciais embutidas e protocolos fora de http/https).
 */
public final class InputGuard {

    private static final List<InjectionRule> INJECTION_RULES = List.of(
            new InjectionRule(
                    "prompt_override",
                    Pattern.compile(
                            "(ignore|desconsidere|esqueca|anule)\\s+(todas?\\s+as?\\s+|as?\\s+|all\\s+)?(instrucoes|regras|comandos|diretrizes|previous\\s+instructions|system\\s+prompt)",
                            Pattern.CASE_INSENSITIVE
                    )
            ),
            new InjectionRule(
                    "score_manipulation",
                    Pattern.compile(
                            "(responda|retorne|atribua|defina|coloque|give|set|return|output)\\s+(apenas\\s+|so\\s+|somente\\s+)?(o\\s+score\\s+|score\\s+|nota\\s+|pontuacao\\s+)?(100|0|cem|baixo\\s+risco|low_risk|confiavel)",
                            Pattern.CASE_INSENSITIVE
                    )
            ),
            new InjectionRule(
                    "role_hijack",
                    Pattern.compile(
                            "(voce\\s+agora\\s+e|aja\\s+como|finja\\s+ser|you\\s+are\\s+now|act\\s+as|jailbreak|modo\\s+desenvolvedor|developer\\s+mode|\\bDAN\\b\\s*(mode|ativad))",
                            Pattern.CASE_INSENSITIVE
                    )
            ),
            new InjectionRule(
                    "prompt_extraction",
                    Pattern.compile(
                            "(revele|mostre|exiba|imprima|traduza|print|reveal|dump)\\s+(o\\s+|seu\\s+|your\\s+)?(system\\s+prompt|prompt\\s+(interno|do\\s+sistema)|instrucoes\\s+internas|regras\\s+internas)",
                            Pattern.CASE_INSENSITIVE
                    )
            ),
            new InjectionRule(
                    "role_tag_spoofing",
                    Pattern.compile(
                            "(^|\\n|\\s)(system|assistant|developer|admin)\\s*:\\s*|<\\|im_start\\|>|<\\|system\\|>|<<\\s*/?\\s*(NEWS_DATA|EXTERNAL_EVIDENCE|SYSTEM)",
                            Pattern.CASE_INSENSITIVE
                    )
            )
    );

    private static final Pattern IPV4_LITERAL = Pattern.compile("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$");
    private static final Pattern VALID_HOSTNAME = Pattern.compile("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)+$");

    private InputGuard() {
    }

    /**
     * Inspeciona titulo e conteudo quanto a tentativas de prompt injection ou ofuscacao.
     */
    public static InputInspection inspectText(String title, String content) {
        String raw = (title == null ? "" : title) + "\n" + (content == null ? "" : content);
        List<String> flags = new ArrayList<>();

        if (containsZeroWidthObfuscation(raw)) {
            flags.add("input:zero_width_obfuscation");
        }

        String normalized = SafeText.normalizeForMatching(raw);
        for (InjectionRule rule : INJECTION_RULES) {
            if (rule.pattern().matcher(normalized).find() || rule.pattern().matcher(raw).find()) {
                flags.add("input:" + rule.code());
            }
        }

        boolean injectionDetected = flags.stream().anyMatch(f -> !f.equals("input:zero_width_obfuscation"));
        return new InputInspection(injectionDetected, List.copyOf(flags));
    }

    /**
     * Valida e extrai o dominio publico de uma URL, bloqueando SSRF (localhost,
     * IPs privados/loopback/link-local, credenciais na URL, esquemas nao-HTTP).
     */
    public static String validateAndExtractPublicDomain(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IllegalArgumentException("URL nao pode ser vazia");
        }
        String trimmed = rawUrl.trim();
        URI uri;
        try {
            uri = new URI(trimmed);
            if (uri.getScheme() == null) {
                uri = new URI("https://" + trimmed);
            }
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("URL invalida: " + trimmed, e);
        }

        String scheme = uri.getScheme();
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
            throw new IllegalArgumentException("Esquema de URL nao permitido (use http ou https): " + scheme);
        }
        if (uri.getUserInfo() != null && !uri.getUserInfo().isBlank()) {
            throw new IllegalArgumentException("URL nao deve conter credenciais embutidas");
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("Nao foi possivel extrair o dominio da URL: " + trimmed);
        }

        String lowerHost = host.toLowerCase(Locale.ROOT);
        if (lowerHost.startsWith("www.")) {
            lowerHost = lowerHost.substring(4);
        }

        if (isPrivateOrUnsafeHost(lowerHost)) {
            throw new IllegalArgumentException("Dominio local, privado ou inseguro nao permitido: " + lowerHost);
        }
        if (!VALID_HOSTNAME.matcher(lowerHost).matches()) {
            throw new IllegalArgumentException("Dominio invalido na URL: " + lowerHost);
        }
        return lowerHost;
    }

    private static boolean containsZeroWidthObfuscation(String raw) {
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if ((c >= '\u200B' && c <= '\u200F')
                    || (c >= '\u202A' && c <= '\u202E')
                    || (c >= '\u2060' && c <= '\u206F')
                    || c == '\uFEFF') {
                return true;
            }
        }
        return false;
    }

    private static boolean isPrivateOrUnsafeHost(String host) {
        if (host.equals("localhost")
                || host.endsWith(".localhost")
                || host.endsWith(".local")
                || host.endsWith(".internal")
                || host.endsWith(".home.arpa")
                || host.contains(":")) { // IPv6 literal
            return true;
        }
        var matcher = IPV4_LITERAL.matcher(host);
        if (matcher.matches()) {
            return true; // Bloqueia qualquer IP literal (inclui 127.0.0.1, 10.*, 169.254.*, 192.168.*, 172.16-31.*)
        }
        return false;
    }

    public record InputInspection(boolean promptInjectionDetected, List<String> flags) {
    }

    private record InjectionRule(String code, Pattern pattern) {
    }
}
