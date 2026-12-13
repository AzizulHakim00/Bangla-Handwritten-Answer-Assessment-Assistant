"""Offline, single-document reviewer. Only an explicit export writes student text."""
from pathlib import Path
import tkinter as tk
from tkinter import filedialog, messagebox, ttk

import numpy as np
import pypdfium2 as pdf
from PIL import Image, ImageOps, ImageTk
from recognize import Reader

INK = "#21233c"
PURPLE = "#5234a3"
PAPER = "#f5f4fa"


def page_image(path, index):
    if path.suffix.lower() == ".pdf":
        with pdf.PdfDocument(str(path)) as doc:
            count = len(doc)
            page = doc[index]
            scale = min(2.5, 2800 / max(page.get_size()))
            image = page.render(scale=scale).to_pil().convert("L")
    else:
        with Image.open(path) as source:
            if source.width*source.height > 40000000:
                raise ValueError("Please crop this image first.")
            image = ImageOps.exif_transpose(source).convert("L")
            image.thumbnail((3600, 3600))
        count = 1
    return image, count


class Desk:
    def __init__(self, root):
        self.root = root
        self.path = None
        self.reader = Reader()
        self.pages = {}
        self.extended = tk.BooleanVar(value=False)
        self.mode = "word_vote"
        self.dirty = False
        root.title("Bangla • Handwriting review")
        root.geometry("1100x720")
        root.minsize(790, 530)
        root.configure(bg=PAPER)
        root.protocol("WM_DELETE_WINDOW", self.close)
        header = tk.Frame(root, bg=INK, padx=22, pady=15)
        header.pack(fill="x")
        def button(frame, label, action, color=PURPLE):
            return tk.Button(frame, text=label, command=action, bg=color, fg="white",
                             activebackground="#7554ce", activeforeground="white", relief="flat",
                             padx=14, pady=7, cursor="hand2", font=("Segoe UI", 10, "bold"))
        tk.Label(header, text="Bangla   /   Handwriting review", bg=INK, fg="white",
                 font=("Segoe UI", 16, "bold")).pack(side="left")
        ttk.Checkbutton(root, text="Use extra OCR views for the next document (slower, experimental)",
                        variable=self.extended).pack(side="bottom", anchor="w", padx=20)
        button(header, "Save text…", self.save, "#126754").pack(side="right")
        button(header, "Open image or PDF…", self.open).pack(side="right", padx=10)
        nav = tk.Frame(root, bg=PAPER, padx=20, pady=12)
        nav.pack(fill="x")
        self.status = tk.Label(nav, text="Offline  •  Choose a JPG, PNG or PDF to begin", bg=PAPER,
                               fg=INK, font=("Segoe UI", 11, "bold"))
        self.status.pack(side="left")
        for label, delta in (("Next  →", 1), ("←  Previous", -1)):
            ttk.Button(nav, text=label, command=lambda d=delta: self.move(d)).pack(side="right", padx=3)
        main = tk.PanedWindow(root, orient="horizontal", bg=PAPER, sashwidth=10, bd=0)
        main.pack(fill="both", expand=True, padx=20, pady=(0, 12))
        self.canvas = tk.Canvas(main, bg="#e4e3ed", highlightthickness=0)
        main.add(self.canvas, width=540, minsize=260)
        self.canvas.bind("<Configure>", lambda _: self.draw())
        panel = tk.Frame(main, bg="white", padx=16, pady=14)
        main.add(panel, minsize=360)
        tk.Label(panel, text="Check against the original", fg=INK, bg="white",
                 font=("Segoe UI", 13, "bold")).pack(anchor="w")
        tk.Label(panel, text="Select a line to zoom in. Amber means confidence below 80%.",
                 fg="#5c5873", bg="white", wraplength=340, justify="left").pack(anchor="w", pady=5)
        self.lines = tk.Listbox(panel, font=("Nirmala UI", 12), height=6, relief="flat",
                                activestyle="none", selectbackground=PURPLE, exportselection=False)
        self.lines.pack(fill="x")
        self.lines.bind("<<ListboxSelect>>", lambda _: self.draw())
        self.detail = tk.Label(panel, text="Line preview", bg=PAPER, fg="#5c5873", height=3)
        self.detail.pack(fill="x", pady=8)
        ttk.Button(panel, text="Compare original reading", command=self.compare).pack(anchor="w")
        tk.Label(panel, text="Editable draft  ·  Review every line", bg="white", fg=INK,
                 font=("Segoe UI", 10, "bold")).pack(anchor="w")
        self.text = tk.Text(panel, wrap="word", undo=True, font=("Nirmala UI", 14), padx=8,
                            pady=8, fg=INK, relief="solid", bd=1, height=6)
        self.text.pack(fill="both", expand=True, pady=5)
        self.text.bind("<<Modified>>", self.changed)
        self.text.configure(state="disabled")

    def compare(self):
        selected = self.lines.curselection()
        if self.path and selected:
            row = self.rows[selected[0]]
            messagebox.showinfo("Selected line", "First view\n" + row["rawText"] +
                                "\n\nCombined reading\n" + row["text"])

    def changed(self, _):
        if self.text.edit_modified():
            self.dirty = True
            self.text.edit_modified(False)

    def discard(self):
        return not self.dirty or messagebox.askyesno("Unsaved edits", "Discard your unsaved corrections?")

    def close(self):
        if self.discard():
            self.root.destroy()

    def open(self):
        name = filedialog.askopenfilename(filetypes=[("Answers", "*.jpg *.jpeg *.png *.pdf")])
        if name and self.discard():
            self.load(Path(name), 0, True)

    def move(self, delta):
        if self.path and 0 <= self.index + delta < self.count:
            self.load(self.path, self.index + delta)

    def capture(self):
        if self.path:
            self.pages[self.index] = self.text.get("1.0", "end-1c")

    def load(self, path, index, fresh=False):
        self.capture()
        prior = self.status["text"]
        self.status.config(text="Reading on this computer…")
        self.root.update_idletasks()
        try:
            image, count = page_image(path, index)
            mode = ("extended" if self.extended.get() else "word_vote") if fresh else self.mode
            _, rows = self.reader.read(np.asarray(image), mode)
        except Exception as error:
            self.status.config(text=prior)
            messagebox.showerror("Cannot read page", str(error))
            return
        if fresh:
            self.mode = mode
            self.pages.clear()
            self.dirty = False
        self.image, self.rows, self.count, self.index, self.path = image, rows, count, index, path
        self.lines.delete(0, "end")
        for i, row in enumerate(rows):
            self.lines.insert("end", f"{row['confidence']:5.1f}%   {row['text']}")
            if row["confidence"] < 80:
                self.lines.itemconfig(i, bg="#ffedc2", fg="#663900")
        self.text.configure(state="normal")
        self.text.delete("1.0", "end")
        self.text.insert("1.0", self.pages.get(index, "\n".join(r["text"] for r in rows)))
        self.text.edit_reset()
        self.text.edit_modified(False)
        self.status.config(text=f"Page {index+1} of {count}   ·   {len(rows)} lines   ·   " +
                           ("Verify the draft" if rows else "No lines found. Transcribe manually."))
        if rows:
            self.lines.selection_set(0)
        self.draw()

    def draw(self):
        if not self.path:
            return
        w, h = max(2,self.canvas.winfo_width()), max(2,self.canvas.winfo_height())
        s = min(w/self.image.width, h/self.image.height)
        tw, th = max(1,int(self.image.width*s)), max(1,int(self.image.height*s))
        left, top = (w-tw)//2, (h-th)//2
        self.photo = ImageTk.PhotoImage(self.image.resize((tw,th)))
        self.canvas.delete("all")
        self.canvas.create_image(left, top, anchor="nw", image=self.photo)
        if not self.lines.curselection():
            self.detail.config(image="", height=3, text="No line selected")
            return
        x,y,r,b = self.rows[self.lines.curselection()[0]]["box"]
        self.canvas.create_rectangle(left+x*tw,top+y*th,left+r*tw,top+b*th,outline=PURPLE,width=3)
        crop = self.image.crop((int(x*self.image.width),int(y*self.image.height),
                                int(r*self.image.width)+1,int(b*self.image.height)+1))
        crop.thumbnail((max(300,self.text.winfo_width()-8),88))
        self.zoom = ImageTk.PhotoImage(crop)
        self.detail.config(image=self.zoom, height=90, text="")

    def save(self):
        if not self.path:
            return
        self.capture()
        partial = len(self.pages) != self.count
        if partial and not messagebox.askyesno("Partial export", "Only visited pages will be saved. Continue?"):
            return
        dest = filedialog.asksaveasfilename(defaultextension=".txt", filetypes=[("Text","*.txt")])
        if dest:
            try:
                if Path(dest).resolve() == self.path.resolve():
                    raise ValueError("Choose a new filename for the text.")
                Path(dest).write_text("\n\n".join(f"[Page {i+1}]\n{t}" for i,t in sorted(self.pages.items())),
                                      encoding="utf-8-sig")
                self.dirty = False
                self.status.config(text=f"Saved {len(self.pages)} of {self.count} pages")
            except (OSError, ValueError) as error:
                messagebox.showerror("Export failed", str(error))


if __name__ == "__main__":
    window = tk.Tk()
    Desk(window)
    window.mainloop()
