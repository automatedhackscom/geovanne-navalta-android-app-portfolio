# GeoFlow 2.0.4 — Messenger Reply Compatibility & Diagnostics

Native Android automation na puwedeng gamitin sa mga app na mabubuksan mula sa launcher ng device. Magdisenyo ng sarili mong mga routine, sequence ng gesture at timing. Kasama ang kumpletong Android Studio source project, Gradle Wrapper at mga unit test. Pananatili ng dating application ID at preference store para sa mga routine ng v1.0.0 at v1.1.0.

## Pagbukas sa Android Studio

1. I-extract ang ZIP sa bagong folder para may kopya ka pa ng dating version. Halimbawa, `D:\AndroidProjects\GeoFlow_v2.0.4`.
2. Sa **File → Open**, piliin ang folder na **GeoFlow** na may `settings.gradle`, `gradlew.bat` at `app`.
3. Sa **Settings → Build, Execution, Deployment → Build Tools → Gradle**, piliin ang JDK 17. Gumamit ng Android Studio na sumusuporta sa Android Gradle Plugin 8.7.3 at Gradle 8.9.
4. Sa **SDK Manager**, tiyaking may Android SDK Platform 35 at Build-Tools 34.0.0. Hayaan ang Gradle Sync na matapos. Kailangan ng internet sa unang download ng Gradle at dependencies.
5. Piliin ang **app**, ikonekta ang device o piliin ang emulator at pindutin ang **Run**.

Minimum na Android 8.0 (API 26). Compile at target SDK 35. Java 17 ang source at target language level. Walang root, custom setup script, account sa GeoFlow o internet permission ang app.

Kung may JDK at SDK na sa Windows, puwedeng gamitin ang CMD mula sa project folder.

```bat
gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Ang debug APK ay nasa `app\build\outputs\apk\debug\app-debug.apk`. Sa macOS/Linux, gamitin ang `./gradlew`. Para sa release, gamitin ang **Generate Signed App Bundle or APK** at ang sarili mong signing key.

Kung mag-a-update mula sa dating version, **huwag i-uninstall ang lumang app**. Gumamit ng parehong signing key at application ID (`com.geo.geoflow`). Mananatili ang lumang routines sa normal na Android in-place update. Kung magkaiba ang signing key ng APK, hindi papayagan ng Android ang in-place update. Ang pag-uninstall o Clear storage ay magbubura ng lokal na data.

## Unang takbo

1. Buksan ang **GeoFlow** at pindutin ang **I-enable**. Basahin ang paliwanag ng serbisyo at buksan ang Android Accessibility settings.
2. Hanapin ang **GeoFlow Controls** sa Installed services o Installed apps. Ikaw ang magbibigay ng system permission. Depende sa phone at paraan ng pag-install, maaaring may restriction sa Accessibility access.
3. Bumalik sa GeoFlow. Kapag **Ready**, piliin ang **Buksan ang demo → Run → Simulan**.
4. Hayaang matapos ang countdown. Dapat makita sa practice screen ang Tap 1 at Swipe 1. May marka rin ng huling gesture.
5. Sa **Mga sample**, may **Pagsasanay** para sa double tap, manual pause at paulit-ulit na swipe. May **Teksto** rin para masubukan ang text insertion sa practice screen. Kapag lumitaw ang Hintay, i-tap ang field mismo, saka pindutin ang Resume. Naka-off ang pagpapakita ng keyboard para sa field na ito sa practice screen. Dapat mapalitan ng “Kumusta, GeoFlow!” ang laman ng field.
6. Pindutin ang **Bumalik sa GeoFlow**. Sa home screen, buksan ang **Kasaysayan** para makita ang resulta.

## Paggawa ng routine

- Pindutin ang **Bagong routine**, maglagay ng pangalan at pumili ng unang app gamit ang launcher app picker. Puwede ring magdagdag ng **Buksan ang app** sa gitna ng routine para lumipat sa ibang app.
- I-save ang bawat hakbang. Sa **+ Hakbang**, mamili ng uri ng automation. May mga nakahandang preset para sa swipe direction at double tap.
- Ang mga coordinate ay porsiyento ng buong screen. Ang kaliwang itaas ay (0%, 0%). Ang sentro ay (50%, 50%). Ang (50%, 76%) → (50%, 25%) ay swipe pataas.
- Pindutin ang umiiral na hakbang para i-edit, ilipat pataas o pababa, kopyahin, magsingit ng bagong hakbang pagkatapos nito o alisin. I-save muna ang draft kung lilipat ng posisyon.
- Pindutin ang **Undo** at **Redo** para sa hanggang 25 pagbabago sa kasalukuyang editor session. Nire-reset ang editor history kapag pumili ng ibang routine o isinara ang app.
- Sa ••• ay may rename, timing, paborito, duplicate, export at delete. Ang paboritong routines ay nasa itaas ng listahan. Gamitin ang search para hanapin ang routine ayon sa pangalan o kaugnay na app.

| Hakbang | Gamit |
| --- | --- |
| Buksan ang app | Buksan ang napiling launcher activity |
| Tap / Long press | Tap sa coordinate, na may adjustable press duration |
| Double tap | Dalawang tap, default na 65 ms ang press at 95 ms ang pagitan |
| Swipe | Gumalaw pataas, pababa, pakaliwa, pakanan o diagonal |
| Maghintay | Oras para mag-load ang screen |
| Back | Android Back sa loob ng target app |
| Hintayin ang Resume | Manu-manong paghahanda ng screen bago ituloy ang routine |
| Ilagay ang teksto | Palitan ang buong laman ng suportadong field na naka-focus |

Para sa long press, subukan ang 700–1000 ms. Maaaring magkaiba ang threshold sa bawat device o app. Ang double tap ay nakadepende rin sa pagkilala ng target app.

## Pagpili ng mga coordinate

### Isang gesture

Sa editor ng tap o swipe, piliin ang **Pumili sa screen → Buksan at pumili**. Bubuksan nito ang target ng hakbang. Iposisyon ang pahina nang mano-mano, pindutin ang **Piliin**, at saka mag-tap o mag-drag sa grid. Babalik sa editor ang coordinate. Pindutin ang **Idagdag** o **I-save ang hakbang**.

Dalawang minuto ang limitasyon ng session. Ang picker ay hindi nagpapatakbo ng naunang mga hakbang sa routine.

### Sunod-sunod na gesture

Sa editor ng routine na may target app, pindutin ang **Sunod-sunod**.

1. Bubuksan ang huling target app ng routine.
2. Ihanda ang tamang pahina at pindutin ang **Piliin**.
3. Mag-tap, mag-long press o mag-swipe sa grid. Makikita ang mga numero at linya ng mga nakuhang hakbang. Kukunin din ang tagal ng bawat galaw sa grid. Maaaring mag-undo sa overlay.
4. Pindutin ang **Iposisyon** kung kailangan mong mag-navigate sa mismong app. Pagkatapos ay pindutin muli ang **Piliin**.
5. Pindutin ang **Tapos** para bumalik sa GeoFlow at tingnan ang listahan. Piliin ang **Idagdag lahat** para i-save sa dulo ng routine.

Ang grid ay humaharang sa mga gesture habang nagmamarka. Iposisyon ang app kapag kailangan mong manu-manong magbukas ng susunod na screen. Ang mga aktuwal na paggalaw mo habang walang grid ay hindi kasama sa draft. Limang minuto ang session. Mag-a-append ito ng hanggang natitirang espasyo sa 100 hakbang. Ang Stop o awtomatikong paghinto sa picker ay magtatapon ng hindi pa naipapasang draft.

## Timing at pagpapatakbo

| Setting | Saklaw |
| --- | --- |
| Mga hakbang | 100 bawat routine |
| Tagal ng press o swipe | 40–3000 ms |
| Ulit ng bawat gesture | 1–30 |
| Pagitan ng mga ulit | 60–60000 ms |
| Pahinga pagkatapos ng hakbang | 0–60000 ms |
| Wait | 100–60000 ms |
| Mga full round | 1–20 |
| Pagitan ng round | 0–60000 ms |
| Countdown | 1–30 segundo |
| Limitasyon ng session | 1 oras kasama ang wait, pause at loading |

Ang **Preview** ay animated na coordinate diagram. Piliin ang hakbang sa slider at tiyaking tama ang direksiyon at target. Wala itong ipapadala sa ibang app.

Sa **Run**, suriin ang pangalan, ang mga package na bubuksan, tinatayang tagal at eksaktong tekstong ilalagay. Piliin ang **Simulan** para sa normal run o **Isa-isang hakbang** para sa supervised testing. Sa isa-isang mode, pindutin ang Resume para sa susunod na hakbang. Ang lahat ng ulit ng isang gesture ay magkakasama sa hakbang nito. Ang explicit na Hintayin ang Resume ay sarili nitong checkpoint.

Ang estimate ay base sa configured duration, interval, round gap at countdown. Magdadagdag ng oras ang Android at loading, at mag-iiba ang tagal ng manual pause. Kapag lampas na sa isang oras ang estimate, kailangan bawasan ang configuration bago tumakbo.

## Floating controls

- **Pause / Resume** – pansamantalang huminto o magpatuloy.
- **Stop** – kanselahin ang mga susunod na hakbang. Maaaring matapos o makansela ang gesture na naipadala na sa Android bago mo pinindot ang Stop.
- Pindutin ang kaliwang label para ilipat ang controls sa itaas o ibaba. I-drag para ilipat nang malaya.
- Bago magpadala ng gesture, sinusuri ang target, screen bounds at nakaharang na system windows. Sinusubukan ding ilipat ang controls kung nasa daanan ng gesture.
- Humihinto ang routine kapag naka-lock ang phone, nagbago ang rotation o laki ng display, nawalan ng aktibong target app, nadiskonekta ang service o naabot ang limitasyon.
- Kung lumabas sa target app ang **Back**, maaaring huminto ang routine. Puwede ring huminto sa pansamantalang system dialog o keyboard.
- Kapag hindi makumpirma ang target sa loob ng 45 segundo ng launch, magtatala ng error.
- Makikita sa Kasaysayan ang huling 50 run, oras, tagal, huling hakbang at resulta. Ang resultang Tapos ay nangangahulugang natapos ang pagkakasunod-sunod sa runner. Hindi nito nakukumpirma ang business result sa ibang app.

## Text insertion

Magdagdag ng Tap o ng manual checkpoint para mapili ang text field bago ang **Ilagay ang teksto**. Hanggang 300 character sa isang linya ang tinatanggap. Papalitan ang laman ng field gamit ang Android Accessibility ACTION_SET_TEXT. Kailangang suportado ng field ang action, visible, enabled, editable at naka-focus sa parehong target window. Ang password fields at mga uri ng input na hindi ordinaryong text ay tinatanggihan.

Hindi gumagana ang lahat ng third-party fields sa Accessibility. Puwedeng magsimula sa sample na **Teksto**. Huwag maglagay ng password, OTP, payment details o ibang sensitibong impormasyon sa routine. Isinasama ang mismong tekstong inilagay mo sa private preferences at sa JSON export. Hindi ito nagbabasa ng umiiral na laman ng field o nagpapadala ng Enter.

## Facebook at Facebook Lite

May Feed sample para sa `com.facebook.katana` at `com.facebook.lite`. Mag-log in at ihanda muna nang mano-mano ang feed. Bubuksan ng sample ang app at magpapahinga nang apat na segundo bago mag-swipe pataas nang dalawang beses. Kung hindi naka-install ang app, palitan ang target gamit ang app picker.

Maaaring bumalik ang Facebook sa huling nakabukas na pahina. Suriin muna ang layout dahil maaaring magbago ang UI at posisyon ng mga button. Ang sample ay para sa pag-navigate sa feed. Walang automatic login, pag-like, pag-post, pag-comment o pagpapadala ng mensahe sa mga nakahandang sample.

## Troubleshooting: Reels/Shorts hindi nag-swipe o nawala ang floating bar

1. Buksan ang Social Automation → Videos. Para sa unang test, gamitin ang **3 video intervals, 5 s Watch, 0 s Pause, 5 s Resume**. Kasama ang unang video sa bilang kaya may hanggang dalawang swipe.
2. Simulan ang session. Maghintay sa automatic feed detection o buksan ang Reels/Shorts tab mismo. Kapag nakikita na ang tunay na full-screen video feed, pindutin ang **Swipe here** sa floating controls. Isara muna ang comments, keyboard at dialogs.
3. Ang **Swipe here** ay isang explicit, supervised swipe-only mode: hindi nito gagawin ang configured real video Pause/Play. Manatili sa video feed sa napiling app. Dahil maaaring magbago ang third-party accessibility labels, ang manual confirmation ay hindi awtomatikong nakakakilala ng lahat ng pagbabago sa loob ng parehong app window. Pindutin ang Stop kung umalis sa feed.
4. Kung hindi makita ng automatic detection ang feed sa loob ng 45 s, mananatili ang controls hanggang karagdagang 120 s para makapag-confirm. Kapag nagbago ang feed/window o hindi available ang playback button, hihintayin ang bagong explicit confirmation; walang blind clicks. Ang screen lock, rotation, pagkawala ng target at 30-minute maximum ay mananatiling safety stop.
5. Pindutin ang Stop o tingnan ang **Huling video session** sa Videos at Home → History. Hindi na kailangang umasa sa Android Toast para malaman ang huling resulta.
6. Sa Android Studio Logcat, filter sa tag na `GeoFlowSocial` at package `com.geo.geoflow`. Makikita ang START, TARGET_ACTIVE, FEED_AUTO_CONFIRMED, FEED_USER_CONFIRMED, CONFIRM_REQUIRED, SWIPE_REQUEST, SWIPE_COMPLETED, SWIPE_REJECTED at END. Walang chat body o video caption na nilalagay sa logs.
7. Kung hindi pa rin nag-swipe, ipadala ang GeoFlowSocial lines mula START hanggang END. Hindi na-verify ang aktuwal na Facebook/YouTube Accessibility tree sa iyong device; iba-iba ang labels at windows depende sa app/version.

## Social Automation (v2.0.0)

Sa Home, buksan ang **Social Automation**. Nasa iisang native dashboard ang Videos, Gallery at Messenger. Hindi kailangan ng root, external AI API, paid SDK o GeoFlow account. Hiwalay ang social settings sa dating routine database.

### Facebook Reels / Facebook Lite / YouTube Shorts

1. I-enable ang GeoFlow Controls sa Accessibility at tiyaking naka-login na ang target app. Piliin ang English UI kung hindi makilala ang localized labels.
2. Sa **Videos**, pumili ng Facebook Reels, Facebook Lite Reels o YouTube Shorts.
3. Itakda ang bilang ng video intervals (1–100), watch time (3–180 segundo), optional actual video pause (0–120 segundo), at play-resume time (1–60 segundo). Kapag 0 ang pause, swipe-only mode ang ginagamit.
4. Pindutin ang **Simulan ang video session → Start**. Susubukang buksan ang app at i-click ang visible na Reels o Shorts tab; maghihintay ng hanggang 45 s sa automatic detection. Kung hindi makita ang tab, buksan ito mismo at pindutin ang Swipe here para sa swipe-only mode; may karagdagang 120 s confirmation window.
5. Sa kilalang feed, magsisimula ang watch timer. Sa timed playback mode, hahanapin ang aktuwal na Pause, maghihintay, hahanapin ang Play/Resume, magpapatuloy sa itinakdang oras, saka mag-swipe pataas. Sa swipe-only mode, watch interval at swipe lang ang gagawin.
6. Ang floating bar ay may Pause/Resume at Stop. Puwedeng i-drag ang label. Ang manual Pause ay laging nagpa-pause ng timer; iko-control din ang playback kung available ang verified button. May live countdown at session count. Ang session ay tumitigil kapag tapos, nag-lock, nag-rotate, nawala ang target/feed, o umabot ng 30 minuto.
7. Sa Home → Kasaysayan, makikita ang session summary at completed intervals. Hindi ito patunay ng view count o engagement.

**Compatibility:** Walang opisyal na universal Accessibility selector para sa third-party UI. Label at resource-ID patterns lamang ang sinusubukan. Kapag ibang UI, A/B rollout, language, comments/modal, o hidden player controls, maaaring maghintay sa explicit swipe-only confirmation o tumigil ang session. Huwag piliting magpatuloy sa maling screen; gumawa ng regular na coordinate routine (may manual Resume checkpoint) kung hindi suportado ang layout. Hindi na-verify sa live Facebook/YouTube device ang mga selectors. Hindi placement, click count, o valid views ang ginagarantiya.

### Gallery video → upload composer

1. Sa **Gallery**, piliin ang **Pumili ng video**. Android system document picker ang ginagamit; isang video lang kada handoff.
2. Pumili ng Facebook, Facebook Lite o YouTube at pindutin ang **Buksan ang upload composer → Open composer**.
3. Ipapasa ang napiling video URI sa target app gamit ang Android ACTION_SEND at temporary read permission. Ang target app ang magtatakda kung feed, Reel, Short o ibang upload editor ang bubuksan.
4. Suriin ang caption, audience at destination, pagkatapos ay i-publish gamit ang target app. Walang awtomatikong final publish, walang bulk upload, at walang paraan para ma-verify ang final upload mula sa GeoFlow. Kung walang supported share handler, gamitin ang native upload picker sa target app.
5. Pindutin ang **Alisin ang selection** para i-release ang retained URI permission. Walang file copy o internet upload sa GeoFlow mismo.

### Messenger

Minimum Android 11 (API 30) para sa notification replies; ang ibang GeoFlow features ay API 26+.

- Sa **Messenger → Notification access settings**, pahintulutan ang **GeoFlow Messenger Replies**. Sa Android 13+, pahintulutan din ang GeoFlow status notifications para makita ang aktibong session at may Turn off button.
- Piliin ang **Single message** para sa sariling template (1–500 characters), o **TXT messages · rotate** para sa naka-import na listahan. Sa **Upload TXT file**, pumili ng UTF-8 plain text file: isang reply message bawat nonblank line. May preview, filename, message count at Remove. Hanggang 256 KiB, 500 messages, at 500 characters bawat message. May halimbawa sa `examples/messenger-auto-replies.txt`. Ang rotation ay magsisimula sa unang linya, susunod sa listahan sa bawat tinanggap na reply action, saka babalik sa simula.
- Itakda ang **Reply ulit sa parehong chat pagkatapos (minuto, 1+)** sa 1 o anumang valid na positive integer. Naka-on bilang default ang **Until I turn it off** (walang fixed session expiry). I-uncheck kung nais ng finite session duration mula 1 minuto; wala na ang dating 60-minute cap.
- Pindutin ang **I-enable / Apply auto-reply** at kumpirmahin. Ang active session ay gumagamit ng snapshot ng templates at settings sa oras ng Apply. Ang bagong import, edit o Remove ay hindi nagbabago ng aktibong session hangga't hindi muling nag-Apply o nag-Turn off. Maaaring gumana sa background habang konektado ang notification listener at may status notification. Walang reboot auto-start.
- **v2.0.4 compatibility:** Hindi na awtomatikong nire-reject ang MessagingStyle notification dahil lang wala ang group flag o local Person, kapag sapat ang natitirang sender/title metadata para sa one-to-one chat. Stable sender IDs take precedence over matching display names. Tinatanggap ang localized/unclassified free-form Reply action kapag unique at Messenger-owned, at pinipili ang malinaw na semantic Reply kung may weaker alternatives. Kilalang groups, self/outgoing, stale, ambiguous at unsupported actions ay rejected.
- **Messenger diagnostics** sa itaas: nakikita ang listener connection, session, incoming Messenger callback count, compatible count, accepted actions, failed at skipped events, at last reason/time. **Scan active notifications (no send)** ay read-only at may Copy report. **Reconnect listener** ay request para sa system binding; Enable / Apply ulit pagkatapos ma-disconnect. Sa Logcat gamitin ang `tag:GeoFlowMessenger`. Walang sender name, message body o conversation identifiers sa diagnostic output.
- **Basic notification compatibility** ay OFF by default. Kung diagnostics ang nagsasabing Basic notification, at nais mong tanggapin ang basic message-format notifications na walang MessagingStyle sender data, i-check at Apply. Requires message category, title, stable timestamp, at Messenger-owned free-form action. Rejects summaries, known groups, outgoing reply history at unsupported inputs. Dahil maaaring kulang ang group/sender metadata, hindi garantisadong makikilala ang group o outgoing notifications sa opt-in mode; gumamit muna ng controlled one-to-one test. Kung walang valid direct Reply action, hindi makakapag-send ang GeoFlow; walang accessibility fallback.
- Hindi iniimbak ang incoming message body. Walang reply sa active notification na nakitang existing noong Apply, at walang automatic retry.
- May duplicate protection, adjustable cooldown bawat conversation (minimum 1 minuto), at minimum 1 minuto sa pagitan ng anumang dalawang automatic reply attempts sa lahat ng chats. Walang dating fixed hourly cap para sa auto-reply. Ang notifications na dumating habang naghihintay ay hindi naka-queue para sa delayed reply. Hindi ito timer na paulit-ulit na nagpapadala kahit walang bagong incoming message. Walang automatic retry. Ang status na **action accepted** ay pagtanggap ng Android sa action, hindi delivery receipt. Maaaring hindi gumana kapag muted, locked-down ang notification data, app UI ang nakaharap nang walang notification, o binago ng Messenger ang notification format.
- Para huminto: **Turn off auto-reply** sa dashboard o sa ongoing notification. Maaaring awtomatikong tumigil kapag binawi ang access, na-disconnect ang listener, na-stop ang process, na-disable ang status notifications o nag-expire ang optional timed session. Tinatanggihan ang bagong auto-reply session kung hindi maipapakita ang status notification.
- Manual Send: **Reply sa napiling notification** → piliin ang sender → ilagay ang message → Send reply (dating stale/duplicate/rate checks: 10-minute chat cooldown at 10 attempts kada oras; shared duplicate protection). **Bagong message sa Messenger** ay magbubukas ng text share composer kung supported, pagkatapos ikaw ang pipili ng recipient at magko-confirm ng send. Walang mass messaging, contact scraping o automated unsolicited outbound chat.
- Ang app ay may system Notification access (malawak na pribilehiyo), ngunit local Messenger notification metadata lang ang sinusuri para rito. Lokal sa app-private preferences ang single template, imported TXT list, filename at settings; walang incoming content log.

## Backup at privacy

Sa **Backup**, puwedeng mag-export ng lahat ng routine. Sa ••• ng editor, puwedeng mag-export ng iisang routine. Gumagamit ang app ng Android document picker. Pumili ng pribadong lokasyon dahil kasama ang mga coordinate at anumang input text. Walang external storage permission na kailangan.

Ang import ay nagbe-validate ng format, sukat, mga hakbang at timing. Ipapakita ang pangalan at target package ng mga bagong routine bago ka pumili ng **Idagdag bilang kopya**. Laging bagong routine ID ang bawat kopya at walang automatic run. Hanggang 200 routine o 2 MiB bawat dokumento. Hindi kasama ang run history sa JSON backup.

Lokal sa SharedPreferences ang mga routine, draft ng picker at kasaysayan. Sa normal na v1.0.0 upgrade, awtomatikong ginagamit ang mga dating routine at default na values para sa mga bagong field. Kung may lumang routine na may sira, sinusubukang basahin ang natitirang routines at magtabi ng lokal na recovery copy. Walang cloud sync, remote commands, screenshot capture, keylogging o internet permission. Ang auto-reply ay kailangang i-enable sa bawat bagong session (timed o until turned off) at hindi awtomatikong nire-resume pagkatapos ng reboot o process restart.

Ang Accessibility service ay may kakayahang makakita ng window information. Sa aktibong session, ginagamit ang package, uri at bounds ng window at ang focus/uri/kakayahan ng field para sa text insertion. Hindi binabasa ang laman ng text field sa regular na routine. Sa Social Automation, ginagamit ang label at resource ID ng suportadong video controls para sa navigation at playback. Maaari mong i-disable ang Accessibility anumang oras.

## Limitasyon

Ang coordinate-based automation ay sensitibo sa orientation, display size, language, keyboard at app updates. Gumagana lamang ang app sa naka-unlock na pangunahing screen at mga launcher app na pinapayagang buksan ng kasalukuyang profile. Maaaring tumanggi ang Android o target app sa protected windows, ilang custom controls at ilang laro. Laging subukan muna sa practice, pagkatapos sa isa-isang mode. Iwasan ang pagbabayad, pagpayag sa permissions, credentials o permanenteng pagbabago ng data.

## Source

| File | Gamit |
| --- | --- |
| MainActivity.java, Ui.java | Interface, routine editor, app picker, import/export at history |
| Routine.java, RunCursor.java | Mga hakbang, sample, validation, timing at execution sequence |
| EditHistory.java | Undo at Redo |
| Codec.java, Store.java | JSON format, local storage, drafts at run history |
| Apps.java | Mga launcher app at pagbukas ng target |
| FlowService.java | Countdown, target checks, gestures, text actions at session lifecycle |
| Controls.java | Floating controls at gesture selection |
| StepPreview.java | Animated coordinate preview |
| PracticeActivity.java | Lokal na gesture at text practice |
| SocialActivity.java, SocialPlan.java | Social dashboard, validated video timers, document picker at messaging controls |
| SocialSession.java, SocialNodes.java | Foreground feed navigation, timed playback/swipes at active-window checks |
| MessengerReplies.java, ReplyNotificationRules.java, ReplyPolicy.java, ReplySchedule.java, ReplyTemplates.java, ReplyStopReceiver.java | Notification replies, deduplication, rate/time limits at visible Stop action |

Tingnan ang `TESTING.md` at `CHANGELOG.md`. Kasama ang opisyal na Gradle Wrapper 8.9 at mga lisensiya nito. Walang personal na keystore, generated APK o local SDK path sa source ZIP.
