import Flutter
import UIKit
import UniformTypeIdentifiers

@main
@objc class AppDelegate: FlutterAppDelegate, FlutterImplicitEngineDelegate {
  func didInitializeImplicitFlutterEngine(_ engineBridge: FlutterImplicitEngineBridge) {
    GeneratedPluginRegistrant.register(with: engineBridge.pluginRegistry)
    if let registrar = engineBridge.pluginRegistry.registrar(forPlugin: "AssessmentFiles") {
      AssessmentFiles.register(with: registrar)
    }
  }
}

private final class AssessmentFiles: NSObject, FlutterPlugin, UIDocumentPickerDelegate,
    UIImagePickerControllerDelegate, UINavigationControllerDelegate {
  private enum Operation {
    case importing
    case exporting
    case photo
  }

  private let files = FileManager.default
  private let limit = 20 * 1024 * 1024
  private var pending: (Operation, FlutterResult)?

  static func register(with registrar: FlutterPluginRegistrar) {
    let channel = FlutterMethodChannel(name: "bangla_assessment/files", binaryMessenger: registrar.messenger())
    let handler = AssessmentFiles()
    handler.clearOldFiles()
    registrar.addMethodCallDelegate(handler, channel: channel)
  }

  func handle(_ call: FlutterMethodCall, result: @escaping FlutterResult) {
    do {
      if call.method == "exportDirectory" {
        result(try directory("exports").path)
        return
      }
      guard pending == nil else {
        result(error("Finish the current file action first."))
        return
      }
      guard var presenter = UIApplication.shared.connectedScenes
          .compactMap({ $0 as? UIWindowScene })
          .first(where: { $0.activationState == .foregroundActive })?
          .keyWindow?.rootViewController else {
        result(error("Open Bangla Assessment before selecting a file."))
        return
      }
      while let presented = presenter.presentedViewController {
        presenter = presented
      }

      let arguments = call.arguments as? [String: Any] ?? [:]
      switch call.method {
      case "pick":
        let types: [UTType] = arguments["zip"] as? Bool == true ? [.zip] : [.pdf, .png, .jpeg]
        let picker = UIDocumentPickerViewController(forOpeningContentTypes: types)
        picker.allowsMultipleSelection = arguments["multiple"] as? Bool == true
        picker.delegate = self
        pending = (.importing, result)
        presenter.present(picker, animated: true)
      case "photo":
        guard UIImagePickerController.isSourceTypeAvailable(.camera) else {
          result(error("A camera is unavailable. You can choose a file instead."))
          return
        }
        let camera = UIImagePickerController()
        camera.sourceType = .camera
        camera.delegate = self
        camera.modalPresentationStyle = .fullScreen
        pending = (.photo, result)
        presenter.present(camera, animated: true)
      case "save":
        guard let path = arguments["path"] as? String,
              let name = arguments["name"] as? String,
              !name.isEmpty, name != ".", name != "..", !name.contains("/") else {
          result(error("The export file is unavailable."))
          return
        }
        let source = URL(fileURLWithPath: path).resolvingSymlinksInPath()
        let root = try directory("exports").resolvingSymlinksInPath().path
        guard source.path.hasPrefix(root + "/"), files.fileExists(atPath: source.path) else {
          result(error("The export file is unavailable."))
          return
        }
        let namedFile = source.deletingLastPathComponent().appendingPathComponent(name)
        if source != namedFile {
          try files.moveItem(at: source, to: namedFile)
        }
        let picker = UIDocumentPickerViewController(forExporting: [namedFile], asCopy: true)
        picker.delegate = self
        pending = (.exporting, result)
        presenter.present(picker, animated: true)
      default:
        result(FlutterMethodNotImplemented)
      }
    } catch {
      result(self.error("The device could not prepare the file."))
    }
  }

  func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
    guard let (operation, _) = pending else { return }
    if operation == .exporting {
      finish(!urls.isEmpty)
      return
    }
    guard urls.count <= 10 else {
      finish(error("Choose up to 10 files at a time."))
      return
    }
    let batch = urls
    DispatchQueue.global(qos: .userInitiated).async {
      var imported: [[String: Any]] = []
      do {
        for url in batch {
          imported.append(try self.copyImport(url))
        }
        DispatchQueue.main.async { self.finish(imported) }
      } catch {
        for item in imported {
          if let path = item["path"] as? String { try? self.files.removeItem(atPath: path) }
        }
        DispatchQueue.main.async {
          self.finish(self.error("Could not read the selection. Use files up to 20 MB each."))
        }
      }
    }
  }

  func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) {
    finish(pending?.0 == .exporting ? false : nil)
  }

  func imagePickerControllerDidCancel(_ picker: UIImagePickerController) {
    picker.dismiss(animated: true) { self.finish(nil) }
  }

  func imagePickerController(
    _ picker: UIImagePickerController,
    didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]
  ) {
    let attachment: Any
    do {
      guard let image = info[.originalImage] as? UIImage,
            let bytes = image.jpegData(compressionQuality: 0.82),
            bytes.count <= limit else {
        picker.dismiss(animated: true) {
          self.finish(self.error("The photo could not be read or exceeds 20 MB."))
        }
        return
      }
      let name = "answer-\(UUID().uuidString.prefix(8)).jpg"
      let destination = try directory("imports").appendingPathComponent(name)
      try bytes.write(to: destination, options: .atomic)
      attachment = ["path": destination.path, "name": name, "size": bytes.count]
    } catch {
      attachment = self.error("The device could not prepare the photo.")
    }
    picker.dismiss(animated: true) { self.finish(attachment) }
  }

  private func copyImport(_ original: URL) throws -> [String: Any] {
    let scoped = original.startAccessingSecurityScopedResource()
    defer { if scoped { original.stopAccessingSecurityScopedResource() } }
    let destination = try directory("imports").appendingPathComponent(UUID().uuidString)
    var copied = 0
    var coordinationError: NSError?
    var copyError: Error?
    NSFileCoordinator().coordinate(readingItemAt: original, options: [], error: &coordinationError) { url in
      do {
        let length = try url.resourceValues(forKeys: [.fileSizeKey]).fileSize
        guard length.map({ $0 > 0 && $0 <= limit }) ?? true else {
          throw CocoaError(.fileReadTooLarge)
        }
        let reader = try FileHandle(forReadingFrom: url)
        defer { try? reader.close() }
        guard files.createFile(atPath: destination.path, contents: nil) else {
          throw CocoaError(.fileWriteUnknown)
        }
        let writer = try FileHandle(forWritingTo: destination)
        defer { try? writer.close() }
        while let chunk = try reader.read(upToCount: 64 * 1024), !chunk.isEmpty {
          copied += chunk.count
          guard copied <= limit else { throw CocoaError(.fileReadTooLarge) }
          try writer.write(contentsOf: chunk)
        }
        guard copied > 0 else { throw CocoaError(.fileReadCorruptFile) }
      } catch {
        copyError = error
      }
    }
    if let failure = copyError ?? coordinationError {
      try? files.removeItem(at: destination)
      throw failure
    }
    return ["path": destination.path, "name": original.lastPathComponent, "size": copied]
  }

  private func directory(_ name: String) throws -> URL {
    let cache = try files.url(for: .cachesDirectory, in: .userDomainMask, appropriateFor: nil, create: true)
    let target = cache.appendingPathComponent("bangla-assessment-" + name, isDirectory: true)
    try files.createDirectory(at: target, withIntermediateDirectories: true)
    return target
  }

  private func clearOldFiles() {
    for bucket in ["imports", "exports"] {
      guard let root = try? directory(bucket),
            let entries = try? files.contentsOfDirectory(at: root, includingPropertiesForKeys: [.creationDateKey])
      else { continue }
      for url in entries {
        if let date = try? url.resourceValues(forKeys: [.creationDateKey]).creationDate,
           Date().timeIntervalSince(date) > 86_400 {
          try? files.removeItem(at: url)
        }
      }
    }
  }

  private func error(_ message: String) -> FlutterError {
    FlutterError(code: "files", message: message, details: nil)
  }

  private func finish(_ value: Any?) {
    let result = pending?.1
    pending = nil
    result?(value)
  }
}
