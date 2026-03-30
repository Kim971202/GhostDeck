<p align="center">
  <img src="https://img.shields.io/badge/-%F0%9F%91%BB%20GhostDeck-0a0e17?style=for-the-badge&labelColor=0a0e17&color=0a0e17" height="40"/>
</p>

<h1 align="center">GhostDeck</h1>

<p align="center">
  <strong>Your Desktop, Everywhere — P2P Remote Desktop with WebRTC</strong>
</p>

<p align="center">
  <em>유령처럼 어디서든 내 데스크톱에 접속한다</em>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Spring_Boot-3.2-6DB33F?style=flat-square&logo=springboot&logoColor=white"/>
  <img src="https://img.shields.io/badge/Java-17+-ED8B00?style=flat-square&logo=openjdk&logoColor=white"/>
  <img src="https://img.shields.io/badge/WebRTC-P2P-333333?style=flat-square&logo=webrtc&logoColor=white"/>
  <img src="https://img.shields.io/badge/Redis-7.x-DC382D?style=flat-square&logo=redis&logoColor=white"/>
  <img src="https://img.shields.io/badge/MySQL-8.0-4479A1?style=flat-square&logo=mysql&logoColor=white"/>
  <img src="https://img.shields.io/badge/Docker-Compose-2496ED?style=flat-square&logo=docker&logoColor=white"/>
  <img src="https://img.shields.io/badge/coturn-TURN_Server-orange?style=flat-square"/>
</p>

<br/>

> **GhostDeck**은 웹 브라우저에서 NAT 뒤에 있는 내 PC를 원격 제어하는 서비스입니다.
> Phase 1(WebSocket Relay) → Phase 2(Scale-out + 모니터링) → Phase 3(WebRTC P2P + TURN 폴백)으로
> 점진적으로 아키텍처를 진화시키며, 각 단계의 **설계 판단(ADR)**과 **성능 측정 결과**를 기록합니다.

<br/>

---

## 📐 Interactive Architecture Document

> [👉 View Full Interactive Design](https://kim971202.github.io/GhostDeck/)

---

## Table of Contents

- [Problem Statement](#-problem-statement)
- [Architecture Overview](#-architecture-overview)
- [Phase Roadmap](#-phase-roadmap)
- [Tech Stack & Selection Rationale](#-tech-stack--selection-rationale)
- [Data Flow](#-data-flow)
- [API Design](#-api-design)
- [Architecture Decision Records (ADR)](#-architecture-decision-records-adr)
- [Project Structure](#-project-structure)
- [Getting Started](#-getting-started)

---

## 🎯 Problem Statement

**"외부 네트워크에서 NAT 뒤에 있는 내 집 PC에 어떻게 접속할 것인가?"**

일반적인 RDP(3389 포트 직접 노출)는 보안 위험이 크고, 공유기 포트포워딩이 필요합니다.
GhostDeck은 이 문제를 **3가지 연결 전략**으로 해결합니다:

```
우선순위 1: WebRTC P2P 직접 연결 (NAT 통과 성공 시 — ~80% 케이스)
우선순위 2: TURN 서버 릴레이    (대칭 NAT 등 P2P 불가 시)
우선순위 3: WebSocket Relay     (TURN 장애 시 최후 폴백)
```

→ **100% 연결 보장** + 가능한 한 서버를 거치지 않는 구조

---

## 🏗 Architecture Overview

### Phase 1 — MVP (WebSocket Relay)

```
📱 Web Browser                    🌐 Spring Boot                    🖥️ PC Agent
┌──────────────┐                 ┌───────────────┐                 ┌──────────────┐
│ Canvas 화면   │ ◄─ WS Binary ─ │ WebSocket     │ ◄─ WS Binary ─ │ 화면 캡처     │
│ 입력 캡처     │ ── WS JSON ──► │ 중계 서버      │ ── WS JSON ──► │ 입력 주입     │
│ JWT 인증     │ ── REST ─────► │ REST API      │                 │ Robot API    │
└──────────────┘                 │ Session Mgr   │                 └──────────────┘
                                 └───────┬───────┘
                                         │
                                ┌────────┴────────┐
                                │  MySQL  │ Redis  │
                                │  계정/기기│ 세션상태│
                                └─────────────────┘
```

### Phase 3 — WebRTC P2P + TURN Fallback

```
📱 Browser ◄ ─ ─ ─ ─ ─ ─ P2P (WebRTC) ─ ─ ─ ─ ─ ─ ► 🖥️ PC Agent
    │                  직접 연결 성공 시                      │
    │                                                       │
    │  시그널링 (SDP/ICE)                  시그널링 (SDP/ICE)  │
    ▼                                                       ▼
┌─────────────────────────────────────────────────────────────┐
│                     Spring Boot Server                       │
│           시그널링 전용 (데이터 중계 안함 = 서버 비용 ↓↓↓)         │
└─────────────────────────────────────────────────────────────┘
                             │
              P2P 실패 시 폴백 ▼
                  ┌──────────────────┐
                  │   TURN Server     │
                  │   (coturn)        │
                  └──────────────────┘
```

---

## 📍 Phase Roadmap

| Phase | 목표 | 핵심 기술 | 상태 |
|:---:|---|---|:---:|
| **v1** | MVP — "화면이 보이고 조작 가능" | Spring Boot, WebSocket, JWT, MySQL, Redis | ✅ |
| **v2** | Scale — "다중 서버 + 운영 관측" | Redis Pub/Sub, Nginx LB, Prometheus, Grafana | 🚧 |
| **v3** | P2P — "서버 비용 80% 절감" | WebRTC, STUN/TURN(coturn), DataChannel | 📋 |

### v1 → v2 → v3 변경 요약

```
v1 (Relay)
├── 모든 화면/입력 데이터가 서버 경유
├── 서버 대역폭 = 세션 수 × ~2MB/s
└── 단일 서버, 동시 ~50세션 한계

v2 (Scale)
├── Nginx 로드밸런서 + Spring Boot 다중 인스턴스
├── Redis Pub/Sub으로 크로스 서버 WS 메시지 라우팅
├── Prometheus + Grafana 실시간 모니터링
└── 자동 재연결 + 백프레셔 + 장애 복구

v3 (P2P)
├── WebRTC P2P 직접 연결 (서버 대역폭 0)
├── Spring Boot = 시그널링 전용 (SDP/ICE 교환만)
├── coturn TURN 서버 (P2P 불가 시 릴레이)
└── P2P → TURN → WS Relay 3단계 폴백
```

---

## 🔧 Tech Stack & Selection Rationale

| Component | Technology | Why This? |
|---|---|---|
| **API Server** | Spring Boot 3.2 | WebSocket 내장, Security 통합, Java 생태계 최적 |
| **WebSocket** | Raw WebSocket (STOMP X) | 바이너리 프레임 중계에 STOMP 오버헤드 불필요 → [ADR-001](#adr-001-raw-websocket-vs-stomp) |
| **인증** | Spring Security + JWT | Stateless, 다중 서버 확장 용이 |
| **DB** | MySQL 8.0 | 계정/기기 = 관계형 모델 적합, 트랜잭션 보장 |
| **세션 저장소** | Redis 7.x | O(1) 조회, TTL 자동 만료, Pub/Sub → [ADR-002](#adr-002-세션-저장소--redis-vs-인메모리) |
| **PC Agent** | Java 17 Desktop App | 서버와 코드 공유, Robot API 내장, 크로스 플랫폼 |
| **화면 인코딩** | JPEG (v1) → H.264 (v3) | v1: 빠른 구현, v3: 70%+ 대역폭 절약 → [ADR-003](#adr-003-화면-인코딩--jpeg-vs-h264) |
| **P2P** | WebRTC | 브라우저 네이티브, ICE/DTLS 내장 → [ADR-004](#adr-004-p2p--webrtc-vs-자체-udp-홀펀칭) |
| **TURN** | coturn (자체 호스팅) | 포트폴리오 차별화 + 비용 절감 → [ADR-005](#adr-005-turn--coturn-자체-호스팅-vs-twilio) |
| **모니터링** | Prometheus + Grafana | 오픈소스, Spring Actuator 연동, 커스텀 메트릭 |
| **배포** | Docker Compose | 로컬 개발 + 단일 서버 운영에 적합 |

---

## 🔀 Data Flow

| Data | Direction | Protocol | Format | Size | Frequency |
|---|---|---|---|---|---|
| 화면 프레임 | Agent → Browser | WS Binary / DataChannel | JPEG (q=60~85) | 20~150 KB/frame | 15~30 FPS |
| 마우스 이벤트 | Browser → Agent | WS JSON / DataChannel | `{type,x,y,btn}` | ~80 bytes | 60Hz max |
| 키보드 이벤트 | Browser → Agent | WS JSON / DataChannel | `{type,key,code}` | ~60 bytes | 타이핑 속도 |
| 클립보드 | 양방향 | WS JSON | `{text}` | ~10 KB max | 이벤트 시 |
| 시그널링 (v3) | 양방향 via Server | WS JSON | SDP/ICE | ~2 KB | 연결 수립 시 |
| 하트비트 | 양방향 | WS Ping/Pong | — | ~2 bytes | 5초 간격 |

---

## 📡 API Design

### Authentication

| Method | Endpoint | Description | Auth |
|---|---|---|---|
| `POST` | `/api/auth/signup` | 회원가입 (email, password, name) | — |
| `POST` | `/api/auth/login` | 로그인 → AccessToken + RefreshToken | — |
| `POST` | `/api/auth/refresh` | 토큰 갱신 | RefreshToken |

### Device Management

| Method | Endpoint | Description | Auth |
|---|---|---|---|
| `POST` | `/api/devices/code` | 등록 코드 발급 (6자리, 5분 TTL) | JWT |
| `POST` | `/api/devices/register` | Agent → 코드로 기기 등록 | 등록코드 |
| `GET` | `/api/devices` | 내 기기 목록 (온라인 상태 포함) | JWT |
| `DELETE` | `/api/devices/{id}` | 기기 등록 해제 | JWT |

### Session

| Method | Endpoint | Description | Auth |
|---|---|---|---|
| `POST` | `/api/sessions` | 원격 세션 생성 (deviceId) | JWT |
| `GET` | `/api/sessions/{id}` | 세션 상태 조회 | JWT |
| `DELETE` | `/api/sessions/{id}` | 세션 종료 | JWT |

### WebSocket Endpoints

| Endpoint | Purpose | Auth |
|---|---|---|
| `ws://host/ws/agent?token=xxx` | PC Agent 연결 (대기 + 데이터 송수신) | DeviceToken |
| `ws://host/ws/client?token=xxx` | Browser 연결 (데이터 송수신) | JWT |

---

## 📝 Architecture Decision Records (ADR)

### ADR-001: Raw WebSocket vs STOMP

| | |
|---|---|
| **상태** | 승인됨 |
| **결정** | Raw WebSocket 사용, STOMP 미사용 |
| **이유** | 바이너리 프레임(JPEG)을 초당 20~30회 중계해야 함. STOMP는 텍스트 기반 프레이밍 오버헤드로 지연 시간에 직접 영향. Raw WS는 바이너리를 그대로 포워딩(zero-copy) 가능. |
| **트레이드오프** | 메시지 라우팅을 직접 구현해야 하지만, 1:1 세션 구조에서는 복잡한 토픽 라우팅이 불필요함 |
| **대안** | gRPC streaming — 강력하지만 브라우저 지원이 제한적(grpc-web 필요) |

### ADR-002: 세션 저장소 — Redis vs 인메모리

| | |
|---|---|
| **상태** | 승인됨 |
| **결정** | Redis에 세션 상태 저장 |
| **이유** | 1) v2 다중 서버에서 세션 공유 필요  2) 서버 재시작 시 세션 복구  3) TTL로 좀비 세션 자동 정리 |
| **트레이드오프** | Redis 의존성 추가, 네트워크 홉 1회(~0.5ms). 서버 간 상태 공유 이점이 훨씬 큼 |
| **대안** | Hazelcast 임베디드 — 별도 인프라 불필요하지만 클러스터 관리 복잡도 증가 |

### ADR-003: 화면 인코딩 — JPEG vs H.264

| | |
|---|---|
| **상태** | 승인됨 (v1: JPEG, v3: H.264) |
| **결정** | v1은 JPEG, v3에서 WebRTC MediaStream(H.264) 도입 |
| **이유** | JPEG는 Java ImageIO로 구현 간단, 모든 브라우저 디코딩 가능. H.264는 프레임 간 압축으로 대역폭 70%+ 절약이나 네이티브 인코더(FFmpeg) 필요 |
| **측정** | 1920×1080 JPEG(q=70) ≈ 80KB/frame × 20fps = **1.6MB/s**. H.264 동일 화질 ≈ **0.3MB/s** |
| **대안** | WebP — JPEG보다 30% 작지만, 인코딩 시간이 2~3배 더 걸려 실시간에 부적합 |

### ADR-004: P2P — WebRTC vs 자체 UDP 홀펀칭

| | |
|---|---|
| **상태** | 승인됨 |
| **결정** | WebRTC 사용 |
| **이유** | 1) 브라우저 네이티브 지원 (플러그인 불필요)  2) ICE/STUN/TURN 프레임워크 내장  3) DTLS-SRTP 암호화 내장  4) NAT 통과 로직 직접 구현 불필요 |
| **트레이드오프** | Agent에서 Java WebRTC 구현 필요 (webrtc-java 라이브러리). 자체 UDP는 가볍지만 TURN/암호화/ICE를 모두 직접 구현해야 함 |

### ADR-005: TURN — coturn 자체 호스팅 vs Twilio

| | |
|---|---|
| **상태** | 승인됨 |
| **결정** | coturn 자체 호스팅 |
| **이유** | 1) 포트폴리오 차별화 — TURN 서버 직접 구축 경험  2) 비용 — Twilio GB당 $0.40 vs 서버 비용만  3) 학습 — NAT 통과 프로토콜 깊이 이해 |
| **트레이드오프** | 운영 부담, 글로벌 분산 어려움. 프로덕션이라면 Twilio 매니지드 서비스가 더 적합할 수 있음 |

---

## 📁 Project Structure

```
ghostdeck/
├── server/                              ← Spring Boot 서버
│   ├── src/main/java/com/ghostdeck/
│   │   ├── config/
│   │   │   ├── WebSocketConfig.java        WS 핸들러 등록
│   │   │   ├── SecurityConfig.java         JWT 필터, CORS
│   │   │   └── RedisConfig.java            RedisTemplate
│   │   ├── auth/
│   │   │   ├── AuthController.java
│   │   │   ├── JwtTokenProvider.java
│   │   │   └── JwtAuthFilter.java
│   │   ├── device/
│   │   │   ├── DeviceController.java
│   │   │   ├── DeviceService.java
│   │   │   ├── Device.java                 JPA Entity
│   │   │   └── DeviceRepository.java
│   │   ├── session/
│   │   │   ├── SessionController.java
│   │   │   ├── SessionService.java
│   │   │   └── RedisSessionStore.java
│   │   ├── websocket/
│   │   │   ├── AgentWebSocketHandler.java
│   │   │   ├── ClientWebSocketHandler.java
│   │   │   ├── RelayService.java            프레임/입력 라우팅 핵심
│   │   │   └── WebSocketSessionRegistry.java
│   │   ├── signaling/                       (v3)
│   │   │   ├── SignalingHandler.java
│   │   │   ├── TurnCredentialService.java
│   │   │   └── ConnectionStrategyService.java
│   │   └── monitoring/
│   │       └── MetricsService.java          Micrometer 메트릭
│   └── src/main/resources/
│       └── application.yml
│
├── agent/                               ← PC Agent (Java Desktop)
│   └── src/main/java/com/ghostdeck/agent/
│       ├── AgentMain.java                  진입점, 시스템 트레이
│       ├── ScreenCaptureThread.java        화면 캡처 + 인코딩
│       ├── InputInjector.java              Robot API 입력 주입
│       ├── ClipboardMonitor.java           클립보드 변경 감지
│       ├── AgentWebSocketClient.java       WS 연결 + 자동 재연결
│       ├── WebRTCClient.java               (v3) P2P 연결
│       └── ConfigStore.java                device_token 로컬 설정
│
├── web-client/                          ← 웹 프론트엔드
│   ├── index.html
│   ├── app.js                             WS/WebRTC + Canvas 렌더링
│   ├── input-handler.js                   키보드/마우스 캡처
│   ├── connection-manager.js              (v3) P2P/TURN/Relay 폴백
│   └── style.css
│
├── infra/
│   ├── docker-compose.yml               MySQL + Redis + Server + TURN
│   ├── nginx.conf                        LB + SSL + WS Upgrade
│   ├── turnserver.conf                   coturn 설정
│   ├── prometheus.yml                    메트릭 수집 설정
│   └── grafana/
│       └── dashboards/                   사전 구성 대시보드
│
├── docs/
│   ├── index.html                        인터랙티브 아키텍처 설계 문서
│   ├── adr/                              아키텍처 의사결정 기록
│   └── api-spec.yaml                     OpenAPI 3.0
│
└── README.md
```

---

## 🚀 Getting Started

### Prerequisites

- Java 17+
- Docker & Docker Compose
- Node.js 18+ (웹 클라이언트 개발 시)

### 1. Clone & Start Infrastructure

```bash
git clone https://github.com/Kim971202/GhostDeck.git
cd ghostdeck

# MySQL, Redis, coturn 실행
docker-compose -f infra/docker-compose.yml up -d
```

### 2. Run Server

```bash
cd server
./gradlew bootRun
```

### 3. Run PC Agent

```bash
cd agent
./gradlew run
# → 등록 코드 입력 프롬프트
```

### 4. Open Web Client

```
http://localhost:8080
# → 로그인 → 기기 선택 → 원격 접속
```

---

<p align="center">
  <strong>GhostDeck</strong> — Built with obsession for latency and architecture.
</p>
