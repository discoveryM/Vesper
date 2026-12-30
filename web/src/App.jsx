import { useState } from "react";
import { Menu, Plus, Search, Settings2, Sparkles, ArrowUp, PanelLeftClose } from "lucide-react";

const suggestions = [
  { title: "Think through an idea", detail: "Explore possibilities and make a plan" },
  { title: "Help me understand", detail: "Break down a difficult topic" },
  { title: "Write something", detail: "Create, rewrite, or improve text" },
  { title: "Solve a problem", detail: "Work through it step by step" }
];

export default function App() {
  const [prompt, setPrompt] = useState("");
  const [sidebarOpen, setSidebarOpen] = useState(true);

  function submitPrompt(event) {
    event.preventDefault();
    if (!prompt.trim()) return;
    alert("The Vesper chat interface is ready. AI connection will be added after Firebase web sign-in and gateway setup.");
  }

  return (
    <main className="app-shell">
      <aside className={sidebarOpen ? "sidebar" : "sidebar sidebar-hidden"}>
        <div className="brand-row">
          <div className="brand-mark">V</div>
          <span className="brand-name">vesper</span>
          <button className="icon-button close-sidebar" onClick={() => setSidebarOpen(false)} aria-label="Close sidebar"><PanelLeftClose size={18}/></button>
        </div>
        <button className="new-chat"><Plus size={17}/> New chat</button>
        <div className="sidebar-search"><Search size={16}/><span>Search chats</span><kbd>⌘ K</kbd></div>
        <div className="sidebar-section">WORKSPACE</div>
        <div className="empty-history">Your conversations will appear here.</div>
        <div className="sidebar-bottom">
          <button className="profile-row"><div className="avatar">V</div><span>Guest workspace</span><Settings2 size={17}/></button>
        </div>
      </aside>

      <section className="main-panel">
        <header className="topbar">
          <div className="top-left">
            {!sidebarOpen && <button className="icon-button" onClick={() => setSidebarOpen(true)} aria-label="Open sidebar"><Menu size={19}/></button>}
            <span className="mobile-brand">vesper</span>
            <span className="workspace-label">AI workspace</span>
          </div>
          <button className="signin-button" onClick={() => alert("Google sign-in will be connected after Firebase web app configuration.")}>Sign in</button>
        </header>

        <div className="welcome-area">
          <div className="sparkle-mark"><Sparkles size={22}/></div>
          <p className="eyebrow">A NEW SPACE TO THINK</p>
          <h1>What’s on your mind<span>?</span></h1>
          <p className="welcome-copy">Ask anything. Explore ideas. Make something useful.</p>

          <div className="suggestion-grid">
            {suggestions.map((item) => (
              <button className="suggestion-card" key={item.title} onClick={() => setPrompt(item.title + ": ")}>
                <strong>{item.title}</strong>
                <span>{item.detail}</span>
              </button>
            ))}
          </div>

          <form className="composer" onSubmit={submitPrompt}>
            <textarea
              value={prompt}
              onChange={(event) => setPrompt(event.target.value)}
              placeholder="Message Vesper..."
              rows={2}
              aria-label="Message Vesper"
            />
            <div className="composer-footer">
              <span className="model-label"><span className="status-dot"/> Model connection coming next</span>
              <button className="send-button" type="submit" disabled={!prompt.trim()} aria-label="Send message"><ArrowUp size={19}/></button>
            </div>
          </form>
          <p className="disclaimer">Vesper is an AI workspace. Check important information independently.</p>
        </div>
      </section>
    </main>
  );
}