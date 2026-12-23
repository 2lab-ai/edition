# SSOT: fold8-device-ready

## Owner's command, verbatim

SSOT_1 (2026-12-23):

> /private/tmp/edition-fold8-handoff-2026-12-22.md
>
> 포함 내용
>
> - 미검증 영역과 사각지대
> - 현재 브랜치·커밋·구현 파일
> - APK·데모·PR·릴리스 링크
> - 테스트와 빌드 receipts
> - 물리 Fold8 검증 잔여 항목
> - 다음 세션 실행 순서
> - 추천 스킬 목록
>
> 현재 가장 중요한 잔여 작업은 실제 Fold8 설치·손 테스트와 GitHub 원격 상태 재확인입니다.
>
> ---
>
> /zworkflow:using-intentfirst /zworkflow:using-dotprd 끝까지 작업 ㄱ

The handoff's six next steps, condensed: (T1) recheck PR #1, prerelease, branch SHA. (T2) install on a physical Fold8 with a receipt. (T3) check cover and inner display: rotation, touch and bottom navigation, fullscreen, server URL prompt, offline cache. (T4) if needed, verify the AI provider on a separate test DB. (T5) after the device check, update the PR body and README. (T6) production keystore only if Play Store or production is needed.

## Intent

- I1: the owner can hold a Fold8 and read Edition on it, and it looks like the demo promised (SSOT_1)
- I2: every claim in the PR, README and release is true of a real Fold8 (inferred)
- I3: the hand test costs the owner one action (inferred)

## Intent task tree

- [ ] I1.1 newspaper layout turns on at real Fold8 sizes. From intent. [build, rev]
- [ ] I1.2 first launch and failure paths of the shell. T3 [build, rev]
- [ ] I1.3 install and hand test on the physical phone. T2, T3 [owner's phone needed]
- [ ] I2.1 GitHub state rechecked. T1 [reuse, rev]
- [ ] I2.2 PR body, README, demo media match what a Fold8 shows. T5 [glue]
- [ ] I3.1 one script that installs, connects and records a plugged-in Fold8. From intent. [glue, rev]

## Diff against the literal request

- added I1.1 (tacit): the handoff assumed the UI works and only needs a hand check. Measured on the right panel size, it does not turn on.
- reshaped T2, T3 (tacit): emulator evidence first, so the hand test does not fail on known defects.
- reshaped T5: text and demo media are corrected now, the physical-device line after the hand test.
- dropped T4 (its own "if needed"): no provider is configured. Recorded as not run.
- dropped T6: no production release was asked for.
