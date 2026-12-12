use super::*;
use herdr_client::protocol::{
    ClientMessage, MAX_FRAME_SIZE, SemanticNotification, endpoint::*, read_message, write_message,
};
use std::os::unix::net::UnixStream;

const TIMEOUT: Duration = Duration::from_secs(3);

fn send(server: &mut UnixStream, message: ServerMessage) {
    write_message(server, &message, MAX_FRAME_SIZE).unwrap();
}

/// The real client worker and screen pump, with a local peer standing in for the SSH bridge.
fn session(visible: bool) -> (Session, UnixStream) {
    let (stream, mut server) = UnixStream::pair().unwrap();
    server.set_read_timeout(Some(TIMEOUT)).unwrap();
    let client = herdr_client::connect_with_connector(
        ConnectTarget::Socket("unused".into()),
        ConnectOptions::default(),
        true,
        move |_, _| Ok(Transport::Remote(stream)),
    )
    .unwrap();
    let (tx, rx) = bounded(EVENT_CAPACITY);
    let session = Session::from_client(client, Arc::new(Shared::new(tx)), rx, Theme::DARK).unwrap();
    session.set_surface_active(visible);
    let hello: ClientMessage = read_message(&mut server, MAX_FRAME_SIZE).unwrap();
    assert!(matches!(hello, ClientMessage::EndpointControl { .. }));
    let mut welcome: Value = serde_json::from_str(include_str!(
        "../../../../crates/herdr-protocol/tests/fixtures/endpoint-welcome-v1.json"
    ))
    .unwrap();
    welcome["methods"] = json!(["client_shell.surface.set"]);
    welcome["capabilities"] = json!([
        "surface_interest",
        "presentation_effects_fence",
        "health_check"
    ]);
    send(
        &mut server,
        ServerMessage::EndpointControl {
            kind: ENDPOINT_WELCOME_KIND.into(),
            data: welcome.to_string(),
        },
    );
    send(
        &mut server,
        ServerMessage::EndpointControl {
            kind: ENDPOINT_SNAPSHOT_KIND.into(),
            data: include_str!(
                "../../../../crates/herdr-protocol/tests/fixtures/endpoint-snapshot-v1.json"
            )
            .into(),
        },
    );
    assert!(matches!(
        session.next_event(TIMEOUT),
        Some(UiEvent::Connected { .. })
    ));
    assert_eq!(session.next_event(TIMEOUT), Some(UiEvent::Snapshot));
    (session, server)
}

fn request(server: &mut UnixStream, active: bool) -> String {
    loop {
        match read_message(server, MAX_FRAME_SIZE).unwrap() {
            ClientMessage::ClientShellHostTheme { .. } => continue,
            ClientMessage::ClientShellEndpointRequest { boot_id, request } => {
                assert_eq!(boot_id, "boot-v1");
                let request: Value = serde_json::from_str(&request).unwrap();
                assert_eq!(request["method"], "client_shell.surface.set");
                assert_eq!(request["params"]["active"], active);
                return request["id"].as_str().unwrap().to_owned();
            }
            other => panic!("unexpected message: {other:?}"),
        }
    }
}

fn acknowledge(server: &mut UnixStream, id: String, active: bool) {
    send(
        server,
        ServerMessage::ClientShellEndpointResponseChunk {
            boot_id: "boot-v1".into(),
            data: json!({"id":id, "result":{"active":active}})
                .to_string()
                .into_bytes(),
            request_id: id,
            final_chunk: true,
        },
    );
}

fn surface(server: &mut UnixStream, revision: u64, text: &str) {
    send(
        server,
        ServerMessage::PaneSurface(PaneSurfaceFrame {
            boot_id: "boot-v1".into(),
            projection_revision: 7,
            surface_revision: revision,
            frame: crate::vt::tests::frame(&[text]),
            panes: vec![],
            splits: vec![],
            popup: None,
            graphics: Default::default(),
        }),
    );
}

#[test]
fn hidden_before_handshake_skips_frames_but_delivers_notifications_and_resumes() {
    let (session, mut server) = session(false);
    let pause = request(&mut server, false);
    for revision in 1..=100 {
        surface(&mut server, revision, &format!("{revision:03}"));
    }
    acknowledge(&mut server, pause, false);
    send(
        &mut server,
        ServerMessage::SemanticNotification(SemanticNotification {
            kind: SemanticNotificationKind::NeedsAttention,
            title: "input needed".into(),
            pane_id: Some("p1".into()),
            body: None,
            sound: None,
            agent: None,
            workspace_id: None,
            tab_id: None,
            position: None,
        }),
    );
    assert!(
        matches!(session.next_event(TIMEOUT), Some(UiEvent::Notification { pane: Some(pane), .. }) if pane == "p1")
    );
    assert!(session.take_frame().is_none());
    session.set_surface_active(true);
    let resume = request(&mut server, true);
    acknowledge(&mut server, resume, true);
    assert_eq!(session.next_event(TIMEOUT), Some(UiEvent::Frame));
    assert_eq!(session.take_frame().unwrap().text((0, 0), (2, 0)), "100");
    surface(&mut server, 101, "new");
    assert_eq!(session.next_event(TIMEOUT), Some(UiEvent::Frame));
    assert_eq!(session.take_frame().unwrap().text((0, 0), (2, 0)), "new");
}

#[test]
fn a_late_pause_response_cannot_leave_the_visible_terminal_suspended() {
    let (session, mut server) = session(true);
    session.set_surface_active(false);
    let pause = request(&mut server, false);
    for _ in 0..50 {
        session.set_surface_active(true);
        session.set_surface_active(false);
    }
    session.set_surface_active(true);
    acknowledge(&mut server, pause, false);
    let resume = request(&mut server, true);
    acknowledge(&mut server, resume, true);
    surface(&mut server, 1, "ok");
    assert_eq!(session.next_event(TIMEOUT), Some(UiEvent::Frame));
    session.disconnect();
    assert!(matches!(
        session.next_event(TIMEOUT),
        Some(UiEvent::Disconnected { .. })
    ));
}

#[test]
fn a_refused_resume_is_retried_without_another_ui_or_server_event() {
    let (session, mut server) = session(false);
    let pause = request(&mut server, false);
    acknowledge(&mut server, pause, false);
    session.set_surface_active(true);
    let resume = request(&mut server, true);
    // The server still reports a paused surface.
    acknowledge(&mut server, resume, false);
    let retry = request(&mut server, true);
    acknowledge(&mut server, retry, true);
    surface(&mut server, 1, "ok");
    assert_eq!(session.next_event(TIMEOUT), Some(UiEvent::Frame));
}

#[test]
fn only_a_matching_successful_reply_changes_confirmed_interest() {
    let (tx, rx) = bounded(EVENT_CAPACITY);
    let shared = Shared::new(tx);
    let mut interest = SurfaceInterest::new();
    interest.pending = Some(("pause".into(), false));
    assert!(!interest.complete("other", None, &shared));
    assert!(interest.pending.is_some());
    assert!(interest.complete("pause", Some(&json!({"error": "busy"})), &shared));
    assert!(interest.confirmed);
    assert!(interest.retry.is_some());
    assert!(rx.is_empty());
}

#[test]
fn a_persistent_resume_failure_warns_only_once_and_recovers_on_success() {
    let (tx, rx) = bounded(EVENT_CAPACITY);
    let shared = Shared::new(tx);
    let mut interest = SurfaceInterest::new();
    interest.confirmed = false;
    for _ in 0..5 {
        interest.pending = Some(("resume".into(), true));
        assert!(interest.complete("resume", None, &shared));
        assert!(!interest.confirmed);
        assert!(interest.retry.take().is_some());
    }
    assert_eq!(rx.try_recv().unwrap(), UiEvent::SurfaceResumeDelayed);
    assert!(rx.is_empty());
    interest.pending = Some(("resume".into(), true));
    let reply = json!({"result":{"active":true}});
    assert!(interest.complete("resume", Some(&reply), &shared));
    assert!(interest.confirmed);
    assert_eq!(interest.failures, 0);
}
