import AppKit
import Observation
import SwiftUI

// MARK: - Kotlin이 보내는 내용 (NativeNode.kt의 NodeFrame과 같은 이름)

struct NodeData: Decodable, Equatable {
    var kind: String
    var label = ""
    var text = ""
    var detail = ""
    var time = ""
    var help = ""
    var monogram = ""
    var on = false
    var enabled = true
    var options: [String] = []
    var selected = 0
    var value = 0.0
    var from = 0.0
    var to = 1.0
    var step = 0.0
    var mark = -1.0
    var tone = ""
    var pictures: [String] = []
}

struct NodeJson: Decodable {
    let id: Int
    let data: NodeData
    let children: [NodeJson]
}

struct NodeFrame: Decodable {
    let handled: Int
    let root: NodeJson
}

/// 화면 항목 하나. 값이 바뀐 항목만 다시 그리도록 항목마다 따로 관찰.
@MainActor @Observable
final class Node: Identifiable {
    let id: Int
    var data: NodeData
    var children: [Node] = []

    init(_ json: NodeJson) {
        id = json.id
        data = json.data
        children = json.children.map(Node.init)
    }

    func apply(_ json: NodeJson) {
        if data != json.data { data = json.data }
        let old = Dictionary(uniqueKeysWithValues: children.map { ($0.id, $0) })
        let next = json.children.map { child -> Node in
            guard let node = old[child.id] else { return Node(child) }
            node.apply(child)
            return node
        }
        if next.map(\.id) != children.map(\.id) { children = next }
    }
}

@MainActor @Observable
final class PopupModel {
    static let shared = PopupModel()
    var screen: Node?
    /// 마지막으로 받은 장면. 뷰를 새로 만들어도 비지 않도록 닫은 뒤에도 유지.
    var scene: CGImage?
    @ObservationIgnored private var sent = 0

    /// 아직 처리하지 않은 조작이 있는 내용은 화면을 옛 값으로 되돌리므로 제외.
    func apply(_ frame: NodeFrame) {
        guard frame.handled >= sent, let json = frame.root.children.first else { return }
        if let screen, screen.id == json.id { screen.apply(json) } else { screen = Node(json) }
    }

    func send(_ node: Node, _ value: String) {
        sent += 1
        Bridge.action(node.id, value)
    }

    func reset() {
        sent = 0
        screen = nil
    }
}

// MARK: - 화면

@MainActor
private func bind<T: Equatable>(_ node: Node, _ key: WritableKeyPath<NodeData, T>) -> Binding<T> {
    Binding(
        get: { node.data[keyPath: key] },
        set: { value in
            guard node.data[keyPath: key] != value else { return }
            node.data[keyPath: key] = value
            PopupModel.shared.send(node, "\(value)")
        }
    )
}

extension View {
    /// 유리는 바탕에만 적용. 내용에 적용하면 어두운 화면에서 강조색 글이 묻히고 경고색이 바램.
    @ViewBuilder func popupGlass() -> some View {
        #if compiler(>=6.2)
        if #available(macOS 26, *) {
            background { Color.clear.glassEffect(.regular, in: RoundedRectangle(cornerRadius: 24)) }
        } else {
            background(.regularMaterial, in: RoundedRectangle(cornerRadius: 24))
        }
        #else
        background(.regularMaterial, in: RoundedRectangle(cornerRadius: 24))
        #endif
    }

    @ViewBuilder func glassButton() -> some View {
        #if compiler(>=6.2)
        if #available(macOS 26, *) { buttonStyle(.glass) } else { buttonStyle(.bordered) }
        #else
        buttonStyle(.bordered)
        #endif
    }

    /// 창 높이를 내용에 맞춤. macOS 14는 고정 높이.
    @ViewBuilder func fitsPanel() -> some View {
        if #available(macOS 15, *) {
            onScrollGeometryChange(for: Double.self) {
                $0.contentSize.height + $0.contentInsets.top + $0.contentInsets.bottom
            } action: { _, height in
                PopupPanel.current?.fit(height)
            }
        } else {
            self
        }
    }

    @ViewBuilder func fixedBar(_ edge: VerticalEdge, @ViewBuilder _ bar: () -> some View) -> some View {
        #if compiler(>=6.2)
        if #available(macOS 26, *) {
            safeAreaBar(edge: edge, spacing: 0, content: bar)
        } else {
            safeAreaInset(edge: edge, spacing: 0, content: bar)
        }
        #else
        safeAreaInset(edge: edge, spacing: 0, content: bar)
        #endif
    }
}

/// 유리의 그림자가 창 모서리에서 네모나게 잘리지 않도록 창에 더하는 투명한 여백.
private let shadowMargin = 24.0

struct PopupView: View {
    var body: some View {
        Group {
            if let screen = PopupModel.shared.screen { ScreenView(node: screen).id(screen.id) } else { Color.clear }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .clipShape(RoundedRectangle(cornerRadius: 24))
        .popupGlass()
        .padding(shadowMargin)
    }
}

/// 고정된 제목 줄과 머리, 넘겨 보는 내용, 고정된 아래 줄.
struct ScreenView: View {
    let node: Node

    private var header: Node? { node.children.first { $0.data.kind == "Header" } }
    private var footer: Node? { node.children.first { $0.data.kind == "Footer" } }
    private var content: [Node] { node.children.filter { $0.data.kind != "Header" && $0.data.kind != "Footer" } }
    private var tabs: Node? { footer?.children.first { $0.data.kind == "Tabs" } }
    private var actions: [Node] { footer?.children.filter { $0.data.kind != "Tabs" } ?? [] }

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 12) {
                ForEach(content) { NodeView(node: $0) }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(12)
        }
        .scrollIndicators(.never)
        .onChange(of: node.data.text, initial: true) { _, title in PopupPanel.current?.title = title }
        .fitsPanel()
        .fixedBar(.top) {
            VStack(alignment: .leading, spacing: 8) {
                if !node.data.label.isEmpty { titleBar }
                if let header { ForEach(header.children) { NodeView(node: $0) } }
            }
            .padding(.horizontal, 12)
            .padding(.top, 12)
            .padding(.bottom, 4)
        }
        .fixedBar(.bottom) {
            if footer != nil {
                VStack(spacing: 0) {
                    Divider()
                    if !actions.isEmpty {
                        HStack(spacing: 8) {
                            if let leading = actions.first { NodeView(node: leading) }
                            Spacer()
                            ForEach(actions.dropFirst()) { NodeView(node: $0) }
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 10)
                    }
                    if let tabs { NodeView(node: tabs).padding(.horizontal, 8).padding(.bottom, 8).padding(.top, 2) }
                }
            }
        }
        .background {
            Button(node.data.detail) { PopupModel.shared.send(node, "undo") }
                .keyboardShortcut("z", modifiers: .command)
                .hidden()
        }
    }

    private var titleBar: some View {
        ZStack {
            Text(node.data.label).font(.headline).lineLimit(1)
            HStack {
                if node.data.on {
                    Button { PopupModel.shared.send(node, "back") } label: { Image(systemName: "chevron.backward") }
                        .glassButton()
                        .buttonBorderShape(.circle)
                        .accessibilityLabel(node.data.help)
                }
                Spacer()
            }
        }
    }
}

private func symbolName(_ icon: String) -> String {
    switch icon {
    case "Settings": "gearshape"
    case "Copy": "doc.on.doc"
    case "Display": "macwindow"
    case "Alerts": "bell"
    case "Advanced": "terminal"
    case "Usage": "gauge.medium"
    case "Team": "person.2"
    case "Bag": "backpack"
    case "Village": "house"
    case "Quest": "map"
    default: "chevron.backward"
    }
}

private func toneColor(_ tone: String) -> Color {
    switch tone {
    case "Critical": .red
    case "Warning": .orange
    default: .green
    }
}

struct NodeView: View {
    let node: Node

    private var data: NodeData { node.data }

    private func send(_ value: String = "") { PopupModel.shared.send(node, value) }

    private var children: some View { ForEach(node.children) { NodeView(node: $0) } }

    var body: some View {
        switch data.kind {
        case "Row":
            HStack(spacing: 8) { children }
        case "Group":
            GroupView(node: node)
        case "Text":
            Text(data.label)
                .font(data.on ? .caption : .body)
                .foregroundStyle(data.on ? .secondary : .primary)
                .fixedSize(horizontal: false, vertical: true)
        case "Line":
            Text(data.label)
                .font(.caption)
                .foregroundStyle(.secondary)
                .lineLimit(2)
                .truncationMode(.tail)
                .fixedSize(horizontal: false, vertical: true)
                .help(data.label)
        case "Scene":
            SceneImage(label: data.label)
        case "LimitRow":
            LimitRowView(node: node)
        case "RingRow":
            RingRowView(node: node)
        case "ValueRow":
            HStack(spacing: 8) {
                Text(data.label)
                Spacer()
                Text(data.text).foregroundStyle(.secondary).monospacedDigit()
            }
            .font(.callout)
            .lineLimit(1)
            .help(data.text)
        case "Note":
            HStack(spacing: 10) {
                if !data.monogram.isEmpty { MarkView(letter: data.monogram, size: 20) }
                if let image = picture(data.pictures.first) { PictureView(image: image) }
                // 설명이 있으면 이름을 본문 글로, 없으면 안내 한 줄을 흐린 글로.
                VStack(alignment: .leading, spacing: 1) {
                    if data.label != data.text {
                        Text(data.label)
                            .font(data.detail.isEmpty ? .caption : .callout)
                            .foregroundStyle(data.detail.isEmpty ? .secondary : .primary)
                    }
                    caption
                }
                .fixedSize(horizontal: false, vertical: true)
                Spacer()
                if !data.text.isEmpty {
                    Button(data.text) { send() }
                        .glassButton()
                        .controlSize(.small)
                        .disabled(!data.enabled)
                        .accessibilityLabel(data.label == data.text ? data.text : "\(data.label), \(data.text)")
                }
            }
        case "NavRow":
            Button { send() } label: {
                HStack(spacing: 10) {
                    if let image = picture(data.pictures.first) {
                        PictureView(image: image)
                    } else {
                        MarkView(letter: data.monogram, size: 28)
                    }
                    VStack(alignment: .leading, spacing: 1) {
                        Text(data.label)
                        Text(data.detail).font(.caption).foregroundStyle(.secondary)
                    }
                    Spacer()
                    Image(systemName: "chevron.forward").foregroundStyle(.tertiary)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
        case "Button":
            Button(data.label) { send() }.glassButton().disabled(!data.enabled)
        case "TextButton":
            Button(data.label) { send() }
                .buttonStyle(.plain)
                .foregroundStyle(.secondary)
                .monospacedDigit()
                .help(data.help)
                .accessibilityHint(data.help)
        case "Icon":
            Button { send() } label: { Image(systemName: symbolName(data.text)) }
                .glassButton()
                .buttonBorderShape(.circle)
                .disabled(!data.enabled)
                .help(data.label)
                .accessibilityLabel(data.label)
        case "MenuButton":
            Menu {
                ForEach(Array(data.options.enumerated()), id: \.offset) { item in
                    Button(item.element) { send("\(item.offset)") }
                }
            } label: {
                Image(systemName: symbolName(data.text))
            }
            .menuIndicator(.hidden)
            .glassButton()
            .buttonBorderShape(.circle)
            .fixedSize()
            .help(data.label)
            .accessibilityLabel(data.label)
        case "Switch":
            VStack(alignment: .leading, spacing: 2) {
                Toggle(isOn: bind(node, \.on)) { Text(data.label).frame(maxWidth: .infinity, alignment: .leading) }
                    .toggleStyle(.switch)
                    .controlSize(.small)
                caption
            }
        case "Reorder":
            ReorderRow(node: node)
        case "Segmented":
            Picker(data.label, selection: bind(node, \.selected)) { options }.pickerStyle(.segmented).labelsHidden()
        case "Tabs":
            TabsView(node: node)
        case "Menu":
            VStack(alignment: .leading, spacing: 2) {
                HStack {
                    // 긴 선택지가 이름을 밀어내지 않도록 이름이 먼저 자리를 가짐.
                    Text(data.label).layoutPriority(1)
                    Spacer()
                    Picker(data.label, selection: bind(node, \.selected)) { options }
                        .pickerStyle(.menu)
                        .labelsHidden()
                }
                caption
            }
        case "Slider":
            VStack(alignment: .leading, spacing: 2) {
                if !data.text.isEmpty {
                    HStack {
                        Text(data.label)
                        Spacer()
                        Text(data.text).monospacedDigit().foregroundStyle(.secondary)
                    }
                    .accessibilityHidden(true)
                }
                slider.labelsHidden()
            }
        case "Field":
            FieldView(node: node)
        case "Map":
            MapRow(data: data)
        case "Banner":
            if let image = picture(data.pictures.first) {
                Image(nsImage: image)
                    .interpolation(.none)
                    .resizable()
                    .aspectRatio(164.0 / 72.0, contentMode: .fit)
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                    .accessibilityLabel(data.label)
                    .accessibilityAddTraits(.isImage)
                    .help(data.label)
            }
        case "More":
            // 끝이 보이면 다음 묶음을 달라고 함. 남은 수가 바뀌면 새 단추로 다시 알림.
            Button(data.label) { send() }
                .buttonStyle(.plain)
                .foregroundStyle(.secondary)
                .frame(maxWidth: .infinity)
                .onAppear { send() }
                .id(data.label)
        case "Choice":
            if data.tone == "Space" {
                Color.clear.frame(maxWidth: .infinity, maxHeight: 1)
            } else if data.tone.hasPrefix("Cell") || data.tone.hasPrefix("Portrait") {
                FigureView(node: node)
            } else {
                ChoiceView(node: node)
            }
        default:
            EmptyView()
        }
    }

    @ViewBuilder private var caption: some View {
        if !data.detail.isEmpty {
            Text(data.detail).font(.caption).foregroundStyle(.secondary).fixedSize(horizontal: false, vertical: true)
        }
    }

    private var options: some View {
        ForEach(Array(data.options.enumerated()), id: \.offset) { Text($0.element).tag($0.offset) }
    }

    @ViewBuilder private var slider: some View {
        if data.step > 0 {
            Slider(value: bind(node, \.value), in: data.from...data.to, step: data.step) { Text(data.label) }
        } else {
            Slider(value: bind(node, \.value), in: data.from...data.to) { Text(data.label) }
        }
    }
}

/// base64 PNG. 없거나 빈 글이면 nil.
private func picture(_ base64: String?) -> NSImage? {
    base64.flatMap { Data(base64Encoded: $0) }.flatMap { NSImage(data: $0) }
}

/// 픽셀이 번지지 않게 늘린 줄 앞의 작은 그림. 이름은 줄의 글이 읽어 줌.
struct PictureView: View {
    let image: NSImage

    var body: some View {
        Image(nsImage: image).interpolation(.none).resizable().frame(width: 32, height: 32).accessibilityHidden(true)
    }
}

/// 차례로 늘어선 땅이나 층. text의 1은 이긴 곳, selected는 지금 곳.
struct MapRow: View {
    let data: NodeData

    var body: some View {
        HStack(alignment: .top, spacing: 2) {
            ForEach(Array(data.options.enumerated()), id: \.offset) { item in
                let here = item.offset == data.selected
                VStack(spacing: 3) {
                    ZStack {
                        Circle().fill(here ? AnyShapeStyle(.tint.opacity(0.25)) : AnyShapeStyle(.quaternary))
                        if let image = picture(data.pictures[item.offset]) {
                            PictureView(image: image)
                        } else if here {
                            Image(systemName: "figure.walk")
                        } else if Array(data.text)[item.offset] == "1" {
                            Image(systemName: "checkmark")
                        } else {
                            Text(data.pictures.isEmpty ? "\(item.offset + 1)" : item.element.filter(\.isNumber)).font(.caption).foregroundStyle(.secondary)
                        }
                    }
                    .frame(width: 44, height: 44)
                    .overlay { if here { Circle().strokeBorder(.tint, lineWidth: 2) } }
                    Text(item.element).font(.caption2).lineLimit(1).minimumScaleFactor(0.7)
                }
                .frame(maxWidth: .infinity)
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(data.label)
    }
}

/// 그림과 이름으로 된 고를 것 하나. text는 base64 PNG, on이면 고른 줄.
struct ChoiceView: View {
    let node: Node

    private var data: NodeData { node.data }

    var body: some View {
        Button { PopupModel.shared.send(node, "") } label: {
            HStack(spacing: 10) {
                if let bytes = Data(base64Encoded: data.text), let image = NSImage(data: bytes) {
                    Image(nsImage: image)
                        .interpolation(.none)
                        .resizable()
                        .frame(width: 48, height: 48)
                        .accessibilityHidden(true)
                }
                VStack(alignment: .leading, spacing: 1) {
                    Text(data.label)
                    if !data.detail.isEmpty {
                        Text(data.detail)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
                Spacer()
                if data.on { Image(systemName: "checkmark").foregroundStyle(.tint) }
            }
            .padding(8)
            .background(.quaternary.opacity(0.5), in: RoundedRectangle(cornerRadius: 12))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(data.on ? .isSelected : [])
    }
}

/// 그림과 이름을 위아래로 둔 칸. text는 base64 PNG, tone이 Shadow로 끝나면 윤곽만. Cell은 누를 수 있음.
struct FigureView: View {
    let node: Node

    private var data: NodeData { node.data }

    var body: some View {
        if data.tone.hasPrefix("Cell") {
            Button { PopupModel.shared.send(node, "") } label: {
                figure(48)
                    .padding(.vertical, 4)
                    .background(.quaternary.opacity(0.5), in: RoundedRectangle(cornerRadius: 10))
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel(data.help.isEmpty ? data.label : data.help)
        } else {
            figure(96).accessibilityElement(children: .combine)
        }
    }

    private func figure(_ size: Double) -> some View {
        let shadow = data.tone.hasSuffix("Shadow")
        return VStack(spacing: 2) {
            if let bytes = Data(base64Encoded: data.text), let image = NSImage(data: bytes) {
                Image(nsImage: image)
                    .renderingMode(shadow ? .template : .original)
                    .interpolation(.none)
                    .resizable()
                    .frame(width: size, height: size)
                    .foregroundStyle(.tertiary)
                    .accessibilityHidden(true)
            }
            Text(data.label).font(.caption).lineLimit(2).multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity)
    }
}

/// 제목과 도구 표시 아래의 둥근 묶음. List는 줄 사이에 선, Plain은 바탕 없는 구역.
struct GroupView: View {
    let node: Node

    private var plain: Bool { node.data.tone == "Plain" }

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            if !node.data.label.isEmpty {
                HStack {
                    Text(node.data.label)
                        .font(plain ? .caption : .headline)
                        .foregroundStyle(plain ? .secondary : .primary)
                    Spacer()
                    if !node.data.monogram.isEmpty { MarkView(letter: node.data.monogram, size: 20) }
                }
                .padding(.horizontal, 4)
            }
            VStack(alignment: .leading, spacing: node.data.tone == "List" ? 7 : 6) {
                ForEach(node.children) { child in
                    if node.data.tone == "List", child.id != node.children.first?.id { Divider() }
                    NodeView(node: child)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, plain ? 4 : 10)
            .padding(.vertical, plain ? 0 : 8)
            .background(.quaternary.opacity(plain ? 0 : 0.5), in: RoundedRectangle(cornerRadius: 12))
        }
    }
}

/// 도구의 두 글자 표시를 담은 둥근 사각형.
struct MarkView: View {
    let letter: String
    let size: Double

    var body: some View {
        Text(letter)
            .font(.system(size: size * 0.5, weight: .semibold))
            .frame(width: size, height: size)
            .background(.quaternary, in: RoundedRectangle(cornerRadius: size / 3))
            .accessibilityHidden(true)
    }
}

/// 이름, 막대, 비율, 시간의 열을 맞춘 한 줄.
struct LimitRowView: View {
    let node: Node

    private var data: NodeData { node.data }

    var body: some View {
        HStack(spacing: 8) {
            Text(data.label).frame(width: 96, alignment: .leading)
            MeterView(data: data)
            value(data.text, "amount", 40)
                .foregroundStyle(data.tone == "Good" ? Color.primary : toneColor(data.tone))
            value(data.time, "time", 84).foregroundStyle(.secondary)
        }
        .font(.callout)
        .monospacedDigit()
        .lineLimit(1)
        .help(data.help)
    }

    private func value(_ text: String, _ action: String, _ width: Double) -> some View {
        Button { PopupModel.shared.send(node, action) } label: { Text(text).frame(width: width, alignment: .trailing) }
            .buttonStyle(.plain)
            .allowsHitTesting(data.on)
    }
}

/// 고리 게이지와 도구 표시가 있는 먼저 볼 것의 한 줄. on이면 흐린 한 줄.
struct RingRowView: View {
    let node: Node

    private var data: NodeData { node.data }

    var body: some View {
        HStack(spacing: 10) {
            if data.on {
                MarkView(letter: data.monogram, size: 18).frame(width: 32)
                Text(data.label)
                Text(data.detail).font(.caption)
                Spacer()
                value(data.time, "time")
            } else {
                ring
                VStack(alignment: .leading, spacing: 1) {
                    Text(data.label)
                    Text(data.detail).font(.caption).foregroundStyle(.secondary)
                }
                Spacer()
                VStack(alignment: .trailing, spacing: 1) {
                    value(data.text, "amount")
                        .foregroundStyle(data.tone == "Good" ? Color.primary : toneColor(data.tone))
                    value(data.time, "time").font(.caption).foregroundStyle(.secondary)
                }
            }
        }
        .foregroundStyle(data.on ? .secondary : .primary)
        .monospacedDigit()
        .lineLimit(1)
        .help(data.help)
    }

    private var ring: some View {
        ZStack {
            Circle().stroke(.quaternary, lineWidth: 3)
            Circle()
                .trim(from: 0, to: data.value)
                .stroke(toneColor(data.tone), style: StrokeStyle(lineWidth: 3, lineCap: .round))
                .rotationEffect(.degrees(-90))
            if data.mark >= 0 {
                Rectangle()
                    .fill(.primary)
                    .frame(width: 2, height: 6)
                    .offset(y: -14.5)
                    .rotationEffect(.degrees(360 * data.mark))
            }
            Text(data.monogram).font(.system(size: 11, weight: .semibold))
        }
        .frame(width: 29, height: 29)
        .padding(1.5)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(data.help)
    }

    private func value(_ text: String, _ action: String) -> some View {
        Button(text) { PopupModel.shared.send(node, action) }.buttonStyle(.plain)
    }
}

/// 그림 아래에 이름을 둔 탭.
struct TabsView: View {
    let node: Node

    var body: some View {
        let icons = node.data.text.split(separator: ",").map(String.init)
        HStack(spacing: 4) {
            ForEach(Array(node.data.options.enumerated()), id: \.offset) { item in
                let on = item.offset == node.data.selected
                Button {
                    node.data.selected = item.offset
                    PopupModel.shared.send(node, "\(item.offset)")
                } label: {
                    VStack(spacing: 2) {
                        Image(systemName: symbolName(icons[item.offset])).font(.title3).frame(height: 22)
                        Text(item.element).font(.caption)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 6)
                    .background(Color.accentColor.opacity(on ? 1 : 0), in: RoundedRectangle(cornerRadius: 10))
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .foregroundStyle(on ? Color.white : Color.secondary)
                .accessibilityAddTraits(on ? .isSelected : [])
            }
        }
    }
}

/// 픽셀이 번지지 않게 늘린 움직이는 장면.
struct SceneImage: View {
    let label: String

    var body: some View {
        Group {
            if let image = PopupModel.shared.scene {
                Image(decorative: image, scale: 1).interpolation(.none).resizable()
            } else {
                Color.clear
            }
        }
        .aspectRatio(164.0 / 72.0, contentMode: .fit)
        .clipShape(RoundedRectangle(cornerRadius: 12))
        .accessibilityElement()
        .accessibilityLabel(label)
        .accessibilityAddTraits(.isImage)
        .help(label)
    }
}

struct MeterView: View {
    let data: NodeData

    var body: some View {
        Gauge(value: data.value) { Text(data.label) }
            .gaugeStyle(.accessoryLinearCapacity)
            .labelsHidden()
            .tint(toneColor(data.tone))
            .overlay {
                if data.mark >= 0 {
                    GeometryReader { box in
                        Rectangle()
                            .fill(.primary)
                            .frame(width: 2)
                            .offset(x: (box.size.width - 2) * min(max(data.mark, 0), 1))
                    }
                }
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(data.help)
    }
}

/// 입력하는 동안에는 되돌아온 값으로 덮지 않는 입력칸. 한글 조합이 끊기지 않게 하는 조치.
struct FieldView: View {
    let node: Node
    @State private var text = ""
    @FocusState private var focused: Bool

    var body: some View {
        TextField(node.data.label, text: $text)
            .textFieldStyle(.roundedBorder)
            .focused($focused)
            .onAppear { text = node.data.text }
            .onChange(of: text) { _, value in
                guard value != node.data.text else { return }
                node.data.text = value
                PopupModel.shared.send(node, value)
            }
            .onChange(of: node.data.text) { _, value in if !focused { text = value } }
    }
}

/// 손잡이를 끌거나 위아래 화살표로 한 칸씩 옮기는 줄.
struct ReorderRow: View {
    let node: Node
    @State private var height = 24.0
    @State private var moved: Int?

    private func send(_ value: String) { PopupModel.shared.send(node, value) }

    private func step(_ delta: Int) {
        send("start")
        send("move:\(delta)")
    }

    var body: some View {
        HStack(spacing: 8) {
            toggle
            Image(systemName: "line.3.horizontal")
                .foregroundStyle(.secondary)
                .frame(width: 24, height: 20)
                .contentShape(Rectangle())
                .gesture(drag)
                .focusable(interactions: .activate)
                .onKeyPress(.upArrow) { step(-1); return .handled }
                .onKeyPress(.downArrow) { step(1); return .handled }
                .accessibilityLabel(node.data.help)
                .accessibilityAdjustableAction { step($0 == .increment ? 1 : -1) }
        }
        .onGeometryChange(for: Double.self) { $0.size.height } action: { height = $0 }
    }

    @ViewBuilder private var toggle: some View {
        if node.data.tone == "Switch" {
            Text(node.data.text).accessibilityHidden(true)
            Spacer()
            Toggle(node.data.label, isOn: bind(node, \.on)).toggleStyle(.switch).controlSize(.small).labelsHidden()
        } else {
            Toggle(node.data.text, isOn: bind(node, \.on))
                .toggleStyle(.checkbox)
                .font(node.data.tone == "Header" ? .headline : .body)
                .accessibilityLabel(node.data.label)
            Spacer()
        }
    }

    private var drag: some Gesture {
        DragGesture(minimumDistance: 2, coordinateSpace: .global)
            .onChanged { value in
                if moved == nil { send("start") }
                var done = moved ?? 0
                let target = Int((value.translation.height / (height + 8)).rounded())
                while done != target {
                    let delta = target > done ? 1 : -1
                    send("move:\(delta)")
                    done += delta
                }
                moved = done
            }
            .onEnded { _ in moved = nil }
    }
}

// MARK: - 창

@MainActor
final class PopupPanel: NSPanel, NSWindowDelegate {
    static var current: PopupPanel?
    private var outsideClicks: Any?
    private var tallest: CGFloat = 0
    private var keepsBottom = false

    override var canBecomeKey: Bool { true }

    static func show(_ frame: NSRect, dark: Bool) {
        let window = frame.insetBy(dx: -shadowMargin, dy: -shadowMargin)
        let panel = PopupPanel(
            contentRect: window,
            styleMask: [.borderless, .nonactivatingPanel],
            backing: .buffered,
            defer: false
        )
        panel.isReleasedWhenClosed = false
        panel.isOpaque = false
        panel.backgroundColor = .clear
        panel.hasShadow = false
        panel.level = .popUpMenu
        panel.setDark(dark)
        panel.contentView = NSHostingView(rootView: PopupView())
        panel.setFrame(window, display: true)
        panel.tallest = window.height
        if let visible = panel.screen?.visibleFrame {
            panel.keepsBottom = frame.minY - visible.minY <= 16 && visible.maxY - frame.maxY > 16
        }
        panel.delegate = panel
        current = panel
        panel.makeKeyAndOrderFront(nil)
        panel.makeFirstResponder(nil)
        panel.outsideClicks = NSEvent.addGlobalMonitorForEvents(matching: [.leftMouseDown, .rightMouseDown]) { _ in
            MainActor.assumeIsolated { panel.dismiss() }
        }
    }

    /// 내용 높이만큼 줄이거나 처음 높이까지 늘림. 아래에 붙여 연 팝업은 아래를, 나머지는 위를 고정.
    func fit(_ height: Double) {
        let next = min(tallest, height.rounded(.up) + shadowMargin * 2)
        guard height > 0, abs(next - frame.height) >= 1 else { return }
        let y = keepsBottom ? frame.minY : frame.maxY - next
        setFrame(NSRect(x: frame.minX, y: y, width: frame.width, height: next), display: true)
    }

    func setDark(_ dark: Bool) { appearance = NSAppearance(named: dark ? .darkAqua : .aqua) }

    /// 조합 중인 한글이 있으면 Esc는 입력기의 몫.
    override func sendEvent(_ event: NSEvent) {
        let composing = (firstResponder as? NSTextView)?.hasMarkedText() == true
        if event.type == .keyDown, event.keyCode == 53, !composing { return dismiss() }
        super.sendEvent(event)
    }

    /// 편집 메뉴가 없는 앱에서도 입력칸의 복사와 붙여넣기가 되게 하는 처리.
    override func performKeyEquivalent(with event: NSEvent) -> Bool {
        let actions = ["x": "cut:", "c": "copy:", "v": "paste:", "a": "selectAll:"]
        if event.modifierFlags.intersection(.deviceIndependentFlagsMask) == .command,
           let action = actions[event.charactersIgnoringModifiers ?? ""],
           firstResponder is NSTextView {
            return NSApp.sendAction(Selector(action), to: nil, from: self)
        }
        return super.performKeyEquivalent(with: event)
    }

    func windowDidResignKey(_ notification: Notification) { dismiss() }

    /// 사용자가 닫은 경우. Kotlin이 알림을 받고 [remove]를 부르기 전에 먼저 감춤.
    private func dismiss() {
        guard PopupPanel.current === self else { return }
        remove()
        Bridge.closed()
    }

    func remove() {
        guard PopupPanel.current === self else { return }
        PopupPanel.current = nil
        if let outsideClicks { NSEvent.removeMonitor(outsideClicks) }
        delegate = nil
        contentView = nil
        close()
    }
}

// MARK: - JNI (dawn.desktop.ui.MacPopup)

/// AppKit 스레드가 Kotlin을 기다리다 서로 멈추지 않도록 따로 둔 줄에서 부르는 Kotlin 함수.
enum Bridge {
    private static let queue = DispatchQueue(label: "dawn.popup.actions")
    nonisolated(unsafe) private static var vm: UnsafeMutablePointer<JavaVM?>?
    nonisolated(unsafe) private static var target: jclass?

    static func connect(_ env: Env, _ object: jobject) {
        guard target == nil, let jni = env.pointee?.pointee else { return }
        _ = jni.GetJavaVM(env, &vm)
        target = jni.NewGlobalRef(env, jni.GetObjectClass(env, object))
    }

    static func action(_ id: Int, _ value: String) {
        call("onAction", "(I[B)V") { env, jni in
            let bytes = Array(value.utf8).map { jbyte(bitPattern: $0) }
            let array = jni.NewByteArray(env, jsize(bytes.count))
            jni.SetByteArrayRegion(env, array, 0, jsize(bytes.count), bytes)
            return [jvalue(i: jint(id)), jvalue(l: array)]
        }
    }

    static func closed() { call("onClosed", "()V") { _, _ in [] } }

    private static func call(
        _ name: String,
        _ signature: String,
        _ arguments: @escaping @Sendable (Env, JNINativeInterface_) -> [jvalue]
    ) {
        queue.async {
            guard let vm, let target else { return }
            withJava(vm) { env, jni in
                let method = jni.GetStaticMethodID(env, target, name, signature)
                jni.CallStaticVoidMethodA(env, target, method, arguments(env, jni))
            }
        }
    }
}

@_cdecl("Java_dawn_desktop_ui_MacPopup_open")
public func popupOpen(_ env: Env, _ object: jobject, _ x: jint, _ y: jint, _ width: jint, _ height: jint, _ dark: jboolean) {
    Bridge.connect(env, object)
    DispatchQueue.main.async {
        PopupPanel.current?.remove()
        let top = NSScreen.screens.first?.frame.maxY ?? 0
        let size = NSSize(width: Int(width), height: Int(height))
        let origin = NSPoint(x: CGFloat(x), y: top - CGFloat(y) - size.height)
        PopupPanel.show(NSRect(origin: origin, size: size), dark: dark != 0)
    }
}

@_cdecl("Java_dawn_desktop_ui_MacPopup_update")
public func popupUpdate(_ env: Env, _ object: jobject, _ frame: jbyteArray) {
    guard let jni = env.pointee?.pointee else { return }
    let count = jni.GetArrayLength(env, frame)
    var data = Data(count: Int(count))
    data.withUnsafeMutableBytes { bytes in
        jni.GetByteArrayRegion(env, frame, 0, count, bytes.bindMemory(to: jbyte.self).baseAddress)
    }
    DispatchQueue.main.async { [data] in
        do {
            PopupModel.shared.apply(try JSONDecoder().decode(NodeFrame.self, from: data))
        } catch {
            NSLog("새벽 원정대 팝업 내용을 읽지 못함: %@", String(describing: error))
        }
    }
}

@_cdecl("Java_dawn_desktop_ui_MacPopup_setDark")
public func popupSetDark(_ env: Env, _ object: jobject, _ dark: jboolean) {
    DispatchQueue.main.async { PopupPanel.current?.setDark(dark != 0) }
}

@_cdecl("Java_dawn_desktop_ui_MacPopup_scene")
public func popupScene(_ env: Env, _ object: jobject, _ width: jint, _ height: jint, _ pixels: jbyteArray) {
    guard let jni = env.pointee?.pointee else { return }
    let (columns, rows) = (Int(width), Int(height))
    let count = jni.GetArrayLength(env, pixels)
    guard columns > 0, rows > 0, Int(count) == columns * rows * 4 else { return }
    var data = Data(count: Int(count))
    data.withUnsafeMutableBytes { bytes in
        jni.GetByteArrayRegion(env, pixels, 0, count, bytes.bindMemory(to: jbyte.self).baseAddress)
    }
    DispatchQueue.main.async { [data] in
        guard let provider = CGDataProvider(data: data as CFData) else { return }
        PopupModel.shared.scene = CGImage(
            width: columns,
            height: rows,
            bitsPerComponent: 8,
            bitsPerPixel: 32,
            bytesPerRow: columns * 4,
            space: CGColorSpaceCreateDeviceRGB(),
            bitmapInfo: CGBitmapInfo(rawValue: CGImageAlphaInfo.premultipliedLast.rawValue),
            provider: provider,
            decode: nil,
            shouldInterpolate: false,
            intent: .defaultIntent
        )
    }
}

@_cdecl("Java_dawn_desktop_ui_MacPopup_close")
public func popupClose(_ env: Env, _ object: jobject) {
    DispatchQueue.main.async {
        PopupPanel.current?.remove()
        PopupModel.shared.reset()
    }
}
