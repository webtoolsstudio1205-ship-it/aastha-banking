/// Opens the main window pointing at the bundled splash screen (`ui/index.html`).
/// The splash page waits for the hosted backend to answer its health check, then
/// navigates the same window to the hosted console.
pub fn run() {
    tauri::Builder::default()
        .run(tauri::generate_context!())
        .expect("error while running the Aastha Banking desktop shell");
}
