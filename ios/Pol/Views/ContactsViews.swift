import Perception
import SwiftUI
import PolCore

struct ContactsView: View {
    @Environment(\.appModel) private var model
    @State private var search = ""
    @State private var adding = false

    var body: some View { WithPerceptionTracking { bodyContent } }

    @ViewBuilder private var bodyContent: some View {
        NavigationStack {
            List {
                // Favourites first, as in the Phone app (the Android phone's starred contacts).
                if search.isEmpty && !model.favourites.isEmpty {
                    Section("Favourites") {
                        ForEach(model.favourites) { c in FavouriteRow(contact: c) }
                    }
                }
                Section(search.isEmpty && !model.favourites.isEmpty ? "All Contacts" : "") {
                    ForEach(filtered) { c in
                        NavigationLink {
                            ContactDetailView(contact: c)
                        } label: {
                            HStack(spacing: 12) {
                                Avatar(name: c.name, photo: c.photo, size: 36)
                                Text(c.name)
                                if c.starred { Image(systemName: "star.fill").font(.caption2).foregroundStyle(.yellow) }
                                if c.phones.contains(where: { model.isBlocked($0.n) }) {
                                    Image(systemName: "nosign").font(.caption2).foregroundStyle(.red)
                                        .accessibilityLabel(Text("Blocked"))
                                }
                            }
                        }
                    }
                }
            }
            .listStyle(.plain)
            .overlay {
                if model.data.contacts.isEmpty { EmptyStateView("No contacts", systemImage: "person.crop.circle") }
            }
            .searchable(text: $search, placement: .navigationBarDrawer(displayMode: .always), prompt: Text("Search contacts"))
            .scrollDismissesKeyboard(.immediately)
            .refreshable { model.requestSync() }
            .navigationTitle("Contacts")
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button { hideKeyboard(); adding = true } label: { Image(systemName: "plus") }.disabled(!model.linkState.isConnected)
                }
            }
            .sheet(isPresented: $adding) { AddContactView().environment(\.appModel, AppModel.shared).environment(\.router, Router.shared) }
        }
    }

    private var filtered: [Contact] {
        guard !search.isEmpty else { return model.data.contacts }
        return model.data.contacts.filter { c in
            SearchText.matches(search, names: [c.name] + c.emails, numbers: c.phones.map(\.n))
        }
    }
}

/// A favourite: tap to call its first number — on a two-SIM phone the tap asks which SIM first,
/// like every other call button (before 1.2.3 it dialled at once on the SIM last used with the
/// number, the one call-start the 1.2.2 chooser missed); ⓘ for the contact.
struct FavouriteRow: View {
    @Environment(\.appModel) private var model
    let contact: Contact
    /// A number waiting on the which-SIM question (two SIMs only; otherwise the tap dials at once).
    @State private var callNumber: String?

    var body: some View { WithPerceptionTracking { bodyContent } }

    @ViewBuilder private var bodyContent: some View {
        HStack(spacing: 12) {
            Avatar(name: contact.name, photo: contact.photo, size: 36)
            VStack(alignment: .leading, spacing: 1) {
                HStack(spacing: 4) {
                    Text(contact.name)
                    if contact.phones.contains(where: { model.isBlocked($0.n) }) {
                        Image(systemName: "nosign").font(.caption2).foregroundStyle(.red)
                            .accessibilityLabel(Text("Blocked"))
                    }
                }
                if let p = contact.phones.first {
                    Text(LocalizedStringKey(p.type.capitalized)).font(.caption).foregroundStyle(.secondary)
                }
            }
            Spacer()
            NavigationLink { ContactDetailView(contact: contact) } label: { Image(systemName: "info.circle") }
                .buttonStyle(.borderless).fixedSize()
        }
        .contentShape(Rectangle())
        .onTapGesture {
            if let p = contact.phones.first {
                if model.canChooseCallSim { callNumber = p.n } else { model.dial(p.n, sub: model.preferredSim(for: p.n)) }
            }
        }
        .modifier(CallSimChooser(number: $callNumber))
        .swipeActions {
            Button { model.setStarred(contact.id, false) } label: { Label("Remove", systemImage: "star.slash") }.tint(.orange)
        }
    }
}

struct ContactDetailView: View {
    @Environment(\.appModel) private var model
    @Environment(\.dismiss) private var dismiss
    /// The contact as it was when the row was tapped; the live copy follows edits and re-syncs.
    let original: Contact
    @State private var editing = false
    @State private var confirmBlock = false
    /// A number waiting on the which-SIM question (two SIMs only; otherwise calls dial at once).
    @State private var callNumber: String?

    init(contact: Contact) { original = contact }
    private var contact: Contact { model.data.contacts.first { $0.id == original.id } ?? original }

    var body: some View { WithPerceptionTracking { bodyContent } }

    @ViewBuilder private var bodyContent: some View {
        List {
            Section {
                VStack(spacing: 10) {
                    Avatar(name: contact.name, photo: contact.photo, size: 96)
                    Text(contact.name).font(.title2.weight(.semibold))
                    if contact.phones.contains(where: { model.isBlocked($0.n) }) {
                        Label("Blocked", systemImage: "nosign").font(.caption.weight(.semibold)).foregroundStyle(.red)
                    }
                }
                .frame(maxWidth: .infinity)
                .listRowBackground(Color.clear)
            }
            Section {
                ForEach(contact.phones, id: \.self) { p in
                    HStack {
                        VStack(alignment: .leading) {
                            Group {
                                if let label = p.label, !label.trimmingCharacters(in: .whitespaces).isEmpty { Text(verbatim: label) }
                                else { Text(LocalizedStringKey(p.type.capitalized)) }
                            }
                            .font(.caption).foregroundStyle(.secondary)
                            Text(model.formatted(p.n)).environment(\.layoutDirection, .leftToRight)
                        }
                        Spacer()
                        Button { openThread(p.n) } label: { Image(systemName: "message.fill").accessibilityLabel(Text("Message")) }.buttonStyle(.borderless)
                        Button { if model.canChooseCallSim { callNumber = p.n } else { model.dial(p.n, sub: model.preferredSim(for: p.n)) } } label: { Image(systemName: "phone.fill").accessibilityLabel(Text("Call")) }
                            .buttonStyle(.borderless).padding(.leading, 12)
                    }
                }
                ForEach(contact.emails, id: \.self) { e in
                    VStack(alignment: .leading) {
                        Text("Email").font(.caption).foregroundStyle(.secondary)
                        Text(e)
                    }
                }
            }
            if !contact.phones.isEmpty {
                Section {
                    // Like Contacts: one row for the whole contact (all of its numbers).
                    let blocked = contact.phones.contains { model.isBlocked($0.n) }
                    Button(role: blocked ? nil : .destructive) {
                        if blocked { for p in contact.phones where model.isBlocked(p.n) { model.setBlocked(p.n, false) } }
                        else { confirmBlock = true }
                    } label: {
                        Text(blocked ? "Unblock this Caller" : "Block this Caller").foregroundStyle(blocked ? Color.accentColor : .red)
                    }
                    .disabled(!model.linkState.isConnected)
                }
            }
        }
        .confirmationDialog(contact.name, isPresented: $confirmBlock, titleVisibility: .visible) {
            Button("Block Contact", role: .destructive) { for p in contact.phones { model.setBlocked(p.n, true) } }
        } message: {
            Text("You will not receive phone calls or messages from people on the block list.")
        }
        .modifier(CallSimChooser(number: $callNumber))
        // Deleted (here, on the Android phone, or from the other client): this page has nothing to show.
        .onChangeCompat(of: model.data.contacts.map(\.id)) { ids in
            if !ids.contains(original.id) { dismiss() }
        }
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .navigationBarTrailing) {
                Button { model.setStarred(contact.id, !contact.starred) } label: {
                    Image(systemName: contact.starred ? "star.fill" : "star").foregroundStyle(contact.starred ? .yellow : .accentColor)
                }
                .accessibilityLabel(Text(contact.starred ? "Remove from Favourites" : "Add to Favourites"))
                .disabled(!model.linkState.isConnected)
            }
            ToolbarItem(placement: .navigationBarTrailing) {
                Button("Edit") { editing = true }.disabled(!model.linkState.isConnected)
            }
        }
        .sheet(isPresented: $editing) {
            EditContactView(contact: contact).environment(\.appModel, AppModel.shared).environment(\.router, Router.shared)
        }
    }

    private func openThread(_ number: String) {
        if let t = model.thread(for: number) {
            Router.shared.open(thread: t)
        } else {
            Router.shared.compose(to: number)   // no conversation yet: a new message to this number
        }
    }
}

struct AddContactView: View {
    @Environment(\.appModel) private var model
    @Environment(\.dismiss) private var dismiss
    @State private var name = ""
    @State private var phone = ""
    @State private var type = "mobile"
    @State private var email = ""
    @FocusState private var nameFocused: Bool
    /// A number handed over by "Add to Contacts" (a recent call, a conversation, the keypad):
    /// the form opens with it filled in and the name field focused, ready to type who it is.
    private let initialPhone: String

    init(initialPhone: String = "") { self.initialPhone = initialPhone }

    var body: some View { WithPerceptionTracking { bodyContent } }

    @ViewBuilder private var bodyContent: some View {
        NavigationStack {
            Form {
                Section { TextField("Name", text: $name).focused($nameFocused) }
                Section {
                    TextField("Phone", text: $phone).keyboardType(.phonePad)
                    Picker("Type", selection: $type) {
                        Text("Mobile").tag("mobile"); Text("Home").tag("home"); Text("Work").tag("work"); Text("Other").tag("other")
                    }
                    TextField("Email", text: $email).keyboardType(.emailAddress).textInputAutocapitalization(.never)
                }
                Section { Text("The contact is saved on your Android phone.").font(.footnote).foregroundStyle(.secondary) }
            }
            .scrollDismissesKeyboard(.interactively)
            .keyboardDoneButton()
            .onAppear {
                if phone.isEmpty { phone = initialPhone }
                if !initialPhone.isEmpty { nameFocused = true }
            }
            .navigationTitle("New contact")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        let n = OTPExtractor.normalizeDigits(phone).trimmingCharacters(in: .whitespaces)
                        model.addContact(name: name, phones: n.isEmpty ? [] : [Phone(n: n, type: type)],
                                         emails: email.isEmpty ? [] : [email])
                        dismiss()
                    }
                    .disabled(name.isEmpty || (phone.isEmpty && email.isEmpty))
                }
            }
        }
    }
}

/// Edit an existing contact, laid out like the iOS Contacts editor: name, then phone and e-mail rows that
/// can be added, retyped and removed. Saving rewrites the contact on the Android phone.
struct EditContactView: View {
    @Environment(\.appModel) private var model
    @Environment(\.dismiss) private var dismiss
    let contact: Contact
    /// A number handed over by "Add to Contacts" ("Add to Existing Contact"): it starts as one
    /// more phone row, unless the contact already has it; saving writes it like any other edit.
    private let appendedNumber: String?

    init(contact: Contact, appendedNumber: String? = nil) {
        self.contact = contact
        self.appendedNumber = appendedNumber
    }

    /// `label`: the number's custom kind from the Android phone ("Satellite"); kept unless another kind is picked.
    struct PhoneRow: Identifiable { let id = UUID(); var number: String; var type: String; var label: String? = nil }
    private struct EmailRow: Identifiable { let id = UUID(); var address: String }
    @State private var name = ""
    @State private var phones: [PhoneRow] = []
    @State private var emails: [EmailRow] = []
    @State private var confirmDelete = false
    private let types = ["mobile", "home", "work", "main", "other"]

    /// Picker tag for "keep the custom kind" (never sent: it goes out as type "other" with the label).
    static let custom = "custom"

    /// What the Android phone stores: a kept custom kind is sent with its label; picking a standard kind for a
    /// custom one sends an empty label (clears it); otherwise no label (protocol §5 contact.update).
    /// A typed number's Persian / Arabic digits become Latin first, as everywhere a number is typed.
    static func phone(from row: PhoneRow) -> Phone {
        let n = OTPExtractor.normalizeDigits(row.number).trimmingCharacters(in: .whitespaces)
        if row.type == custom, let label = row.label { return Phone(n: n, type: "other", label: label) }
        return Phone(n: n, type: row.type, label: row.label != nil ? "" : nil)
    }

    var body: some View { WithPerceptionTracking { bodyContent } }

    @ViewBuilder private var bodyContent: some View {
        NavigationStack {
            Form {
                Section {
                    HStack { Spacer(); Avatar(name: name.isEmpty ? contact.name : name, photo: contact.photo, size: 80); Spacer() }
                        .listRowBackground(Color.clear)
                    TextField("Name", text: $name)
                }
                Section {
                    ForEach($phones) { $p in
                        HStack {
                            Picker("", selection: $p.type) {
                                if let label = p.label { Text(verbatim: label).tag(Self.custom) }
                                ForEach(types, id: \.self) { Text(LocalizedStringKey($0.capitalized)).tag($0) }
                            }
                            .labelsHidden().fixedSize()
                            TextField("Phone", text: $p.number).keyboardType(.phonePad)
                                .environment(\.layoutDirection, .leftToRight)
                        }
                    }
                    .onDelete { phones.remove(atOffsets: $0) }
                    Button { phones.append(PhoneRow(number: "", type: "mobile")) } label: {
                        Label("Add phone", systemImage: "plus.circle.fill")
                    }
                }
                Section {
                    ForEach($emails) { $e in
                        TextField("Email", text: $e.address).keyboardType(.emailAddress).textInputAutocapitalization(.never)
                    }
                    .onDelete { emails.remove(atOffsets: $0) }
                    Button { emails.append(EmailRow(address: "")) } label: {
                        Label("Add email", systemImage: "plus.circle.fill")
                    }
                }
                Section { Text("Changes are saved on your Android phone.").font(.footnote).foregroundStyle(.secondary) }
                Section {
                    Button(role: .destructive) { confirmDelete = true } label: { Text("Delete contact") }
                        .disabled(!model.linkState.isConnected)
                }
            }
            .scrollDismissesKeyboard(.interactively)
            .keyboardDoneButton()
            .confirmationDialog("Delete contact", isPresented: $confirmDelete, titleVisibility: .visible) {
                Button("Delete", role: .destructive) { model.deleteContact(id: contact.id); dismiss() }
            } message: {
                Text("This contact will be deleted from your Android phone.")
            }
            .navigationTitle("Edit contact")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") {
                        let ps = phones.map { Self.phone(from: $0) }.filter { !$0.n.isEmpty }
                        let es = emails.map { $0.address.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
                        model.updateContact(id: contact.id, name: name.trimmingCharacters(in: .whitespaces), phones: ps, emails: es)
                        dismiss()
                    }
                    .disabled(name.trimmingCharacters(in: .whitespaces).isEmpty || !model.linkState.isConnected)
                }
            }
            .onAppear {
                name = contact.name
                phones = contact.phones.map { p in
                    let label = p.label.flatMap { $0.trimmingCharacters(in: .whitespaces).isEmpty ? nil : $0 }
                    return PhoneRow(number: p.n, type: label != nil ? Self.custom : (types.contains(p.type) ? p.type : "other"), label: label)
                }
                if let extra = appendedNumber, !extra.isEmpty,
                   !contact.phones.contains(where: { PhoneNumber.matchKey($0.n) == PhoneNumber.matchKey(extra) }) {
                    phones.append(PhoneRow(number: extra, type: "mobile"))
                }
                emails = contact.emails.map { EmailRow(address: $0) }
            }
        }
    }
}

/// Pick which contact a bare number belongs to ("Add to Existing Contact"): tapping one opens its
/// editor with the number appended as a new row; when the editor closes, this picker closes with it.
struct ContactPickerView: View {
    @Environment(\.appModel) private var model
    @Environment(\.dismiss) private var dismiss
    let number: String
    @State private var search = ""
    @State private var editing: Contact?

    var body: some View { WithPerceptionTracking { bodyContent } }

    @ViewBuilder private var bodyContent: some View {
        NavigationStack {
            List(filtered) { c in
                Button { editing = c } label: {
                    HStack(spacing: 12) {
                        Avatar(name: c.name, photo: c.photo, size: 36)
                        VStack(alignment: .leading, spacing: 1) {
                            Text(c.name).foregroundStyle(.primary)
                            if let p = c.phones.first {
                                Text(model.formatted(p.n)).font(.caption).foregroundStyle(.secondary)
                                    .environment(\.layoutDirection, .leftToRight)
                            }
                        }
                    }
                }
            }
            .listStyle(.plain)
            .overlay {
                if filtered.isEmpty { EmptyStateView("No contacts", systemImage: "person.crop.circle") }
            }
            .searchable(text: $search, placement: .navigationBarDrawer(displayMode: .always), prompt: Text("Search contacts"))
            .scrollDismissesKeyboard(.immediately)
            .navigationTitle("Add to Existing Contact")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
            }
            .sheet(isPresented: Binding(get: { editing != nil }, set: { if !$0 { editing = nil } }),
                   onDismiss: { dismiss() }) {
                if let c = editing {
                    EditContactView(contact: c, appendedNumber: number)
                        .environment(\.appModel, AppModel.shared).environment(\.router, Router.shared)
                }
            }
        }
    }

    private var filtered: [Contact] {
        guard !search.isEmpty else { return model.data.contacts }
        return model.data.contacts.filter { c in
            SearchText.matches(search, names: [c.name] + c.emails, numbers: c.phones.map(\.n))
        }
    }
}

/// "Add to Contacts" for a number that is not saved yet, wherever a bare number can be acted on
/// (a recent call, a conversation, the keypad, a number inside a message): asks whether to create
/// a new contact with the number or add it to an existing one, then runs that flow. The caller sets
/// `number` to start; it clears itself. Mirrors `CallSimChooser`'s shape.
struct AddToContacts: ViewModifier {
    @Environment(\.appModel) private var model
    @Binding var number: String?
    @State private var stage: Stage?

    private enum Stage: Identifiable {
        case create(String)
        case pick(String)
        var id: String {
            switch self {
            case .create(let n): return "create-\(n)"
            case .pick(let n): return "pick-\(n)"
            }
        }
    }

    func body(content: Content) -> some View {
        content
            .confirmationDialog(number.map { model.displayName($0) } ?? "",
                                isPresented: Binding(get: { number != nil },
                                                     set: { if !$0 { number = nil } }),
                                titleVisibility: .visible) {
                if let n = number {
                    Button { stage = .create(n); number = nil } label: { Text("Create New Contact") }
                    Button { stage = .pick(n); number = nil } label: { Text("Add to Existing Contact") }
                }
            } message: {
                Text("Create a new contact with this number, or add it to one you already have.")
            }
            .sheet(item: $stage) { s in
                Group {
                    switch s {
                    case .create(let n): AddContactView(initialPhone: n)
                    case .pick(let n): ContactPickerView(number: n)
                    }
                }
                .environment(\.appModel, AppModel.shared).environment(\.router, Router.shared)
            }
    }
}

extension View {
    /// Presents the "Add to Contacts" question and flow while `number` is set.
    func addToContacts(number: Binding<String?>) -> some View { modifier(AddToContacts(number: number)) }
}
