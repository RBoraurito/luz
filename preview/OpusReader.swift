import AppKit
import WebKit

// Render one public Opus Dei page in an isolated reader, without access to the user's browser.
guard CommandLine.arguments.count == 2, let url = URL(string: CommandLine.arguments[1]),
      url.absoluteString == "https://opusdei.org/es-do/page/publicaciones-recientes/" ||
      url.absoluteString.range(of: #"^https://opusdei[.]org/es-do/article/[a-zA-Z0-9_-]+/$"#,options:.regularExpression) != nil
else { exit(1) }
let app = NSApplication.shared
app.setActivationPolicy(.prohibited)
final class Reader: NSObject, WKNavigationDelegate {
    let view = WKWebView(frame: NSRect(x:0,y:0,width:1024,height:800))
    private var targets = Set<String>()
    private func allowed(_ candidate: URL?) -> Bool {
        guard let path = candidate?.absoluteString else { return false }
        return targets.contains(path)
    }
    func start(_ url: URL) {
        targets.insert(url.absoluteString)
        targets.insert(url.absoluteString.replacingOccurrences(of:"/es-do/article/",with:"/es/article/"))
        view.navigationDelegate = self
        view.load(URLRequest(url:url))
        DispatchQueue.main.asyncAfter(deadline:.now()+14) { exit(2) }
    }
    func webView(_ webView: WKWebView, decidePolicyFor navigationAction: WKNavigationAction, decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        decisionHandler(navigationAction.targetFrame?.isMainFrame == true && allowed(navigationAction.request.url) ? .allow : .cancel)
    }
    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        guard allowed(webView.url) else { exit(3) }
        view.evaluateJavaScript("document.querySelector('main#content')?.outerHTML || ''") { value, error in
            if let html = value as? String, !html.isEmpty, html.utf8.count <= 3000000 {
                FileHandle.standardOutput.write(Data(html.utf8))
                exit(0)
            }
        }
    }
}
let reader = Reader()
reader.start(url)
app.run()
