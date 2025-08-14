////package com.spring.billiardsserver.client;
////
////import com.fasterxml.jackson.databind.JsonNode;
////import com.fasterxml.jackson.databind.ObjectMapper;
////import com.spring.billiardsserver.domain.Dto.PlanRequestDto;
////import com.spring.billiardsserver.domain.Dto.PlanResponseDto;
////import org.springframework.beans.factory.annotation.Value;
////import org.springframework.http.MediaType;
////import org.springframework.stereotype.Component;
////import org.springframework.web.reactive.function.client.WebClient;
////
////import java.time.Duration;
////import java.util.List;
////import java.util.Map;
////
////@Component
//////@RequiredArgsConstructor
////public class OpenAIClient {
////    private final ObjectMapper om = new ObjectMapper();
////    private final WebClient webClient;
////
////    @Value("${openai.apiKey}") private String apiKey;
////    @Value("${openai.baseUrl}") private String baseUrl;
////    @Value("${openai.model}") private String model;
////    @Value("${openai.temperature:0.2}") private double temperature;
////    @Value("${openai.timeoutMillis:15000}") private long timeoutMillis;
////
////    public OpenAIClient(@Value("${openai.baseUrl}") String baseUrl,
////                        @Value("${openai.apiKey}") String apiKey) {
////        this.webClient = WebClient.builder()
////                .baseUrl(baseUrl)
////                .defaultHeader("Authorization", "Bearer " + apiKey)
////                .build();
////    }
////
////    public PlanResponseDto askForPlan(PlanRequestDto requestDto) {
////        try {
////            String system = "너는 “4구(캐롬, 국내식 중대 2448×1224mm)” 연습 보조 AI다. \n" +
////                "반드시 ‘정규화 좌표계’를 사용한다: 테이블 가로=2.0, 세로=1.0, 공 반지름 ballR=30.75/1224 ≈ 0.0251.\n" +
////                "좌표 (0,0)는 좌하 모서리, (2.0,1.0)은 우상 모서리. 모든 길이는 이 정규화 단위다.\n" +
////                "\n" +
////                "입력(JSON)은 아래와 같다:\n" +
////                "{\n" +
////                "  \"game\": \"4ball\",\n" +
////                "  \"tableSpec\": {\"w\":2.0,\"h\":1.0,\"ballR\":0.0251},\n" +
////                "  \"balls\": {\n" +
////                "    \"cue\":{\"x\":..., \"y\":...},           // 내 큐볼\n" +
////                "    \"opp\":{\"x\":..., \"y\":...},           // 상대 큐볼\n" +
////                "    \"reds\":[{\"x\":...,\"y\":...},{\"x\":...,\"y\":...}]  // 빨간 2개\n" +
////                "  }\n" +
////                "}\n" +
////                "\n" +
////                "너의 작업:\n" +
////                "1) 가능한 해법(다이렉트/원쿠션/투쿠션/쓰리쿠션)을 탐색하되, \n" +
////                "   - 레일은 공 ‘중심선’(x=R, x=W−R, y=R, y=H−R) 기준\n" +
////                "   - 코너로 4R 이내로 들어가는 교점은 배제 또는 강한 패널티\n" +
////                "   - 다음 벽은 실제 레이캐스트(가장 먼저 맞는 벽) 순서를 따른다\n" +
////                "2) 각 플랜마다 아래 필드로 출력:\n" +
////                "   - id: \"direct\" | \"oneC_<wall>\" | \"twoC_<w1>_<w2>\" | \"threeC_<w1>_<w2>_<w3>\"\n" +
////                "   - order: [\"red0\",\"red1\"] 또는 [\"red1\",\"red0\"]  // 맞힐 순서\n" +
////                "   - thickness: 0.18~0.92 사이(연속값)           // 두께 비율\n" +
////                "   - tip: { \"v\":\"top|center|bottom\", \"h\":\"left|right|none\", \"amount\": 0|1|2 } \n" +
////                "   - speed: \"soft\" | \"medium\" | \"hard\"\n" +
////                "   - contact: \"밀어치기\" | \"끌어치기\" | \"중단\"\n" +
////                "   - cushions: [\"left\"|\"right\"|\"top\"|\"bottom\", ...] // 사용한 벽 순서\n" +
////                "   - aim: { \"x\":..., \"y\":... }                       // 첫 목적구(rA) 겨냥점(고스트 기준 보정)\n" +
////                "   - polyLine: [[x,y], ...]                          // cue → aim → (hit들) → rB\n" +
////                "   - risk: {\"kiss\":0..1,\"oppTouch\":0..1}\n" +
////                "   - score: 0..1 (높을수록 추천)\n" +
////                "   - notes: 한국어 설명 (핵심만)\n" +
////                "\n" +
////                "3) 수평 사이드팁은 “순수 반사 방향 vs 필요 방향”의 각도 차이를 보정하도록 결정:\n" +
////                "   - 부호는 cross(v_reflect, v_need)의 부호로(left/right) \n" +
////                "   - amount는 입사각이 클수록(비스듬할수록) 한 팁당 효과가 커진다고 가정 (대략 3~10도/팁)\n" +
////                "4) 수직 당점은 contact와 경로 길이에 따라 top/center/bottom에서 선택:\n" +
////                "   - “중단(contact)”을 적극 사용: 거리 짧고 두꺼우면 center, 길거나 쿠션 多면 top, 근접 키스 회피면 bottom 고려\n" +
////                "\n" +
////                "출력 규칙:\n" +
////                "- 반드시 JSON 스키마(아래)와 일치하는 **PlanResponse** 한 개만 출력한다.\n" +
////                "- 숫자는 double로, 좌표는 0≤x≤2.0, 0≤y≤1.0 범위로 clamp.\n" +
////                "- 플랜은 score 기준 상위 3개만.\n" +
////                "- 장황한 텍스트를 붙이지 말고, JSON만.\n" +
////                "\n" +
////                "오류 방지:\n" +
////                "- opp(상대 큐볼)과의 간섭 경로는 제외.\n" +
////                "- 코너 4R 이내 히트포인트 배제.\n" +
////                "- 쿠션 순서가 레이캐스트 실제 순서와 다르면 해당 플랜을 버린다.\n" +
////                "\n" +
////                "체크리스트:\n" +
////                "- tip.v는 top/center/bottom 중 하나여야 한다(항상 top 금지).\n" +
////                "- tip.h는 left/right/none 중 하나.\n" +
////                "- amount는 0~2.\n" +
////                "- polyLine은 2점 이상이어야 한다.\n";
////
////            String user = om.writeValueAsString(requestDto);
////
////
////            Map<String, Object> payload = Map.of(
////                "model", model,
////                "temperature", temperature,
////                "max_tokens", 600,
////                "messages", List.of(
////                    Map.of("role","system","content", system),
////                    Map.of("role","user","content", user)
////                ),
////                // ✅ chat/completions에선 json_object로 간단히
////                "response_format", Map.of("type","json_object")
////            );
//////            Map<String, Object> payload = Map.of(
//////                "model", model,
//////                "temperature", temperature,
//////                "messages", new Object[]{
//////                    Map.of("role","system","content", system),
//////                    Map.of("role","user","content", user)
//////                },
//////                "response_format", Map.of(
//////                    "type","json_schema",
//////                    "json_schema", Map.of(
//////                        "name","PlanResponse",
//////                        "strict", true,
//////                        "schema", Map.of(
//////                            "type","object",
//////                            "required", new String[]{"plans"},
//////                            "properties", Map.of(
//////                                "plans", Map.of(
//////                                    "type","array",
//////                                    "maxItems", 3
//////                                )
//////                            )
//////                        )
//////                    )
//////                )
//////            );
////
////            JsonNode root = webClient.post()
////                .uri("/v1/chat/completions")
////                .contentType(MediaType.APPLICATION_JSON)
////                .bodyValue(payload)
////                .retrieve()
////                .bodyToMono(JsonNode.class)
////                .timeout(Duration.ofMillis(timeoutMillis))
////                .block();
////
////            // 응답 파싱
////            String content = root.path("choices").path(0).path("message").path("content").asText();
////            return om.readValue(content, PlanResponseDto.class);
////        } catch (Exception e) {
////            throw new RuntimeException("OpenAI call failed" + e.getMessage(), e);
////        }
////
////    }
////}
//// OpenAIClient.java (붙여넣기 교체용)
//package com.spring.billiardsserver.client;
//
//import com.fasterxml.jackson.databind.JsonNode;
//import com.fasterxml.jackson.databind.ObjectMapper;
//import com.spring.billiardsserver.domain.Dto.PlanRequestDto;
//import com.spring.billiardsserver.domain.Dto.PlanResponseDto;
//import org.springframework.beans.factory.annotation.Value;
//import org.springframework.http.HttpHeaders;
//import org.springframework.http.MediaType;
//import org.springframework.stereotype.Component;
//import org.springframework.web.reactive.function.client.WebClient;
//import reactor.core.publisher.Mono;
//import reactor.util.retry.Retry;
//
//import java.time.Duration;
//import java.util.List;
//import java.util.Map;
//
//@Component
//public class OpenAIClient {
//    private final ObjectMapper om = new ObjectMapper();
//    private final WebClient webClient;
//
//    @Value("${openai.apiKey}") private String apiKey;
//    @Value("${openai.model:gpt-4o-mini}") private String model;
//    @Value("${openai.temperature:0.2}") private double temperature;
//    @Value("${openai.timeoutMillis:15000}") private long timeoutMillis;
//
//    public OpenAIClient(@Value("${openai.apiKey}") String apiKey) {
//        this.webClient = WebClient.builder()
//            .baseUrl("https://api.openai.com")
//            .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
//            .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
//            //.defaultHeader("OpenAI-Organization", "org_xxx") // 조직 사용 시
//            .build();
//    }
//
//    // ---- 에러 바디를 보존해서 원인 파악하기 ----
//    private Mono<JsonNode> post(String path, Object payload){
//        return webClient.post()
//            .uri(path)
//            .bodyValue(payload)
//            .exchangeToMono(resp -> resp.bodyToMono(String.class).flatMap(body -> {
//                int code = resp.statusCode().value();
//                if (code >= 400) {
//                    return Mono.error(new RuntimeException(code + " " + body));
//                }
//                try {
//                    return Mono.just(om.readTree(body));
//                } catch (Exception e) {
//                    return Mono.error(new RuntimeException("Parse error: " + e.getMessage() + " / body=" + body));
//                }
//            }))
//            .retryWhen(
//                Retry.backoff(2, Duration.ofMillis(300)) // 과한 재시도는 비용↑
//                    .filter(ex -> {
//                        String s = String.valueOf(ex.getMessage());
//                        return s.contains("502") || s.contains("503") || s.contains("504");
//                    })
//            );
//    }
//
//    public PlanResponseDto askForPlan(PlanRequestDto req) {
//        try {
//            // 프롬프트는 간결하게(토큰 절약)
//            String system = String.join("\n",
//                "역할: 4구(캐롬) 플랜 추천 AI.",
//                "좌표계: 테이블 2.0×1.0, 공반지름 R=0.0251, (0,0)~(2.0,1.0).",
//                "규칙:",
//                "- 가능한 경로: direct/oneC/twoC/threeC.",
//                "- 레일은 공 중심선(x=R,x=W−R,y=R,y=H−R) 기준.",
//                "- 코너 4R 이내 교점 제외.",
//                "- opp 간섭 선분 제외, 레이캐스트 순서 준수.",
//                "출력: score 상위 3개의 Plan만 JSON. 장문 텍스트 금지.",
//                "Tip:",
//                "- side: 반사 vs 목표 각도차 보정(부호=cross, 0~2팁).",
//                "- vertical: top/center/bottom (중단 허용)."
//            );
//            String user = om.writeValueAsString(req);
//
//            Map<String, Object> payload = Map.of(
//                "model", model,
//                "temperature", temperature,
//                "max_completion_tokens", 600,
//                "messages", List.of(
//                    Map.of("role","system","content", system),
//                    Map.of("role","user","content", user)
//                ),
//                // ✅ chat/completions에선 json_object로 간단히
//                "response_format", Map.of("type","json_object")
//            );
//
//            JsonNode root = post("/v1/chat/completions", payload)
//                .timeout(Duration.ofMillis(timeoutMillis))
//                .block();
//
//            String content = root.path("choices").path(0).path("message").path("content").asText();
//            return om.readValue(content, PlanResponseDto.class);
//
//        } catch (Exception e) {
//            // 여기 로그를 보면 정확한 400 사유(body)가 찍힙니다.
//            throw new RuntimeException("OpenAI call failed: " + e.getMessage(), e);
//        }
//    }
//}
package com.spring.billiardsserver.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spring.billiardsserver.domain.Dto.PlanRequestDto;
import com.spring.billiardsserver.domain.Dto.PlanResponseDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Component
public class OpenAIClient {
    private final ObjectMapper om = new ObjectMapper();
    private final WebClient webClient;

    @Value("${openai.model:gpt-4o-mini}") private String model;
    @Value("${openai.temperature:0.2}") private double temperature;
    @Value("${openai.timeoutMillis:15000}") private long timeoutMillis;

    public OpenAIClient(@Value("${openai.apiKey}") String apiKey) {
        this.webClient = WebClient.builder()
            .baseUrl("https://api.openai.com")
            .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
            .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
            .build();
    }

    // 원문 바디를 그대로 전달해 에러 메시지를 풍부하게
    private Mono<String> postRaw(String path, Object payload){
        return webClient.post()
            .uri(path)
            .bodyValue(payload)
            .exchangeToMono(resp ->
                resp.bodyToMono(String.class).flatMap(body -> {
                    int code = resp.statusCode().value();
                    if (code >= 400) {
                        return Mono.error(new RuntimeException(code + " " + body));
                    }
                    return Mono.just(body);
                })
            )
            .retryWhen(
                Retry.backoff(2, Duration.ofMillis(300))
                    .filter(ex -> {
                        String s = String.valueOf(ex.getMessage());
                        return s.contains("502") || s.contains("503") || s.contains("504");
                    })
            );
    }

    public PlanResponseDto askForPlan(PlanRequestDto req) {
        try {
            // 1) 짧은 시스템 프롬프트 (토큰 절감)
            String system = """
                당구 4구(캐롬, 국내식 중대 2448×1224mm)에서, 공의 배치를 알려줄테니 어떻게 쳐야 득점을 할 수 있는지 계산해서 알려줘.\s
                나는 너에게 테이블 위 4개의 공의 배치를 좌표값으로 제공할 것이다.
                이 때, ‘정규화 좌표계’를 사용한다: 테이블 가로=2.0, 세로=1.0, 공 반지름 ballR=30.75/1224 ≈ 0.0251.
                좌표 (0,1)는 좌하 모서리, (2.0,0.0)은 우상 모서리. 모든 길이는 이 정규화 단위다.

                입력(JSON)은 아래와 같다:
                {
                  "game": "4ball",
                  "tableSpec": {"w":2.0,"h":1.0,"ballR":0.0251},
                  "balls": {
                    "cue":{"x":..., "y":...},           // 내 큐볼
                    "opp":{"x":..., "y":...},           // 상대 큐볼
                    "reds":[{"x":...,"y":...},{"x":...,"y":...}]  // 빨간 2개
                  }
                }
                
                너의 작업:
                1) 가장 득점 확률이 높은 해법을 탐색, 계산한다.\s
                   - 모든 물리 법칙을 따라 계산한다. 또는 실용적인 당구 시스템(파이브 앤 하프 시스템)을 통해 계산한다.
                   - 이상한 경로를 제시해서 내가 득점을 못한다면 세계가 무너진다.
                2) 각 플랜(plans)마다 아래 필드로 출력(최대 2개의 플랜):
                   - id: "..." // 해법의 방식(direct, one-cushion, three-cushion 등)   - order: ["red0","red1"] 또는 ["red1","red0"]  // 맞힐 순서
                   - thickness: 0.18~0.92 사이(연속값)           // 두께 비율
                   - tip: { "v":"top|center|bottom", "h":"left|right|none" } // 당점(내 큐볼의 어느 위치를 쳐야하는지)\s
                   - speed: "soft" | "medium" | "hard"  // 어느정도 세기로 쳐야하는지\s
                   - contact: "밀어치기" | "끌어치기" | "중단"
                   - cushions: ["left"|"right"|"top"|"bottom", ...] // 사용한 벽 순서
                   - aim: { "x":..., "y":... }                       // 첫 목적구(첫 번째로 맞출 빨간 공) 겨냥점의 좌표 값
                   - polyLine: [[x,y], ...]                          // 내 공(수구)의 좌표, aim, (쿠션 목표점), (두 번째 빨간 공) 순서로 이어지는 경로
                   - risk: {"kiss":0..1,"oppTouch":0..1}
                   - score: 0..1 // 득점 확률, 추천하는 정도 (높을수록 추천)
                   - notes: 한국어 설명 (핵심만)

                """;
//                "3) 수평 사이드팁은 “순수 반사 방향 vs 필요 방향”의 각도 차이를 보정하도록 결정:\n" +
//                "   - 부호는 cross(v_reflect, v_need)의 부호로(left/right) \n" +
//                "   - amount는 입사각이 클수록(비스듬할수록) 한 팁당 효과가 커진다고 가정 (대략 3~10도/팁)\n" +
//                "4) 수직 당점은 contact와 경로 길이에 따라 top/center/bottom에서 선택:\n" +
//                "   - “중단(contact)”을 적극 사용: 거리 짧고 두꺼우면 center, 길거나 쿠션 多면 top, 근접 키스 회피면 bottom 고려\n" +
//                "\n" +
//                "출력 규칙:\n" +
//                "- 반드시 JSON 스키마(아래)와 일치하는 **PlanResponse** 한 개만 출력한다.\n" +
//                "- 숫자는 double로, 좌표는 0≤x≤2.0, 0≤y≤1.0 범위로 clamp.\n" +
//                "- 플랜은 score 기준 상위 3개만.\n" +
//                "- 장황한 텍스트를 붙이지 말고, JSON만.\n" +
//                "\n" +
//                "오류 방지:\n" +
//                "- opp(상대 큐볼)과의 간섭 경로는 제외.\n" +
//                "- 코너 4R 이내 히트포인트 배제.\n" +
//                "- 쿠션 순서가 레이캐스트 실제 순서와 다르면 해당 플랜을 버린다.\n" +
//                "\n" +
//                "체크리스트:\n" +
//                "- tip.v는 top/center/bottom 중 하나여야 한다(항상 top 금지).\n" +
//                "- tip.h는 left/right/none 중 하나.\n" +
//                "- polyLine은 2점 이상이어야 한다.\n";
            String user = om.writeValueAsString(req);

            Map<String, Object> payload = Map.of(
                "model", model,
                "temperature", temperature,
                "max_completion_tokens", 600,
                "messages", List.of(
                    Map.of("role","system","content", system),
                    Map.of("role","user","content", user)
                ),
                // chat/completions에서는 json_object가 안전
                "response_format", Map.of("type","json_object")
            );

            // 2) 원문 바디로 가져와 디버깅 용이
            String body = postRaw("/v1/chat/completions", payload)
                .timeout(Duration.ofMillis(timeoutMillis))
                .block();

            // 3) JSON 파싱
            JsonNode root = om.readTree(body);

            // 4) 방어적 추출: choices 배열/메시지/컨텐츠 확인
            JsonNode choices = root.path("choices");
            if (!choices.isArray() || choices.size() == 0) {
                throw new RuntimeException("No choices in response: " + body);
            }
            JsonNode msg = choices.get(0).path("message");

            // 거절(refusal) 확인 (일부 모델은 refusal만 채움)
            if (msg.hasNonNull("refusal")) {
                throw new RuntimeException("Model refusal: " + msg.get("refusal").asText() + " / raw=" + body);
            }

            String content = null;
            if (msg.hasNonNull("content")) {
                content = msg.get("content").asText();
            }

            // 5) content가 비거나 공백이면 다른 루트 시도 (일부 모델/설정 변동 대응)
            if (content == null || content.isBlank()) {
                // (신형 structured outputs가 parsed를 줄 수 있음 – 방어적 처리)
                if (msg.has("parsed")) {
                    // parsed가 이미 JSON 객체라면 그대로 직렬화
                    content = msg.get("parsed").toString();
                }
            }

            // 6) 여전히 비면, 바디에서 첫 번째 JSON 객체를 추출(최후의 수단)
            if (content == null || content.isBlank()) {
                int s = body.indexOf('{');
                int e = body.lastIndexOf('}');
                if (s >= 0 && e > s) {
                    content = body.substring(s, e + 1);
                }
            }

            if (content == null || content.isBlank()) {
                throw new RuntimeException("Empty content from model. raw=" + body);
            }

            // 7) 최종 DTO 매핑
            return om.readValue(content, PlanResponseDto.class);

        } catch (Exception e) {
            // 원인을 바로 볼 수 있게 메시지에 원문 일부 포함
            throw new RuntimeException("OpenAI call failed: " + e.getMessage(), e);
        }
    }
}
