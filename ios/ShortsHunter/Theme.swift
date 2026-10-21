import SwiftUI
import UIKit

/// Design tokens of `docs/04_DESIGN_SYSTEM.md` §2-§4, same hex values as Android `ui/theme/Color.kt` /
/// `BrandPalette.kt`. The only file with color literals. Also compiled into the ShieldConfiguration extension
/// (alert palette).
enum Theme {
    // MARK: Brand scheme (light / dark), dynamic color off (D13)

    static let primary = dynamic(0x3F51B5, 0xBAC3FF)
    static let onPrimary = dynamic(0xFFFFFF, 0x08218A)
    static let primaryContainer = dynamic(0xDEE0FF, 0x2A3A9E)
    static let onPrimaryContainer = dynamic(0x00105C, 0xDEE0FF)
    static let secondary = dynamic(0x2E7D32, 0x8BD48E)
    static let onSecondary = dynamic(0xFFFFFF, 0x00390A)
    static let secondaryContainer = dynamic(0xC8E6C9, 0x1B5E20)
    static let onSecondaryContainer = dynamic(0x0A3D0E, 0xC8E6C9)
    static let tertiary = dynamic(0x8A5100, 0xFFB95C)
    static let onTertiary = dynamic(0xFFFFFF, 0x4A2800)
    static let tertiaryContainer = dynamic(0xFFDDB3, 0x6A3C00)
    static let onTertiaryContainer = dynamic(0x2C1600, 0xFFDDB3)
    static let error = dynamic(0xBA1A1A, 0xFFB4AB)
    static let onError = dynamic(0xFFFFFF, 0x690005)
    static let errorContainer = dynamic(0xFFDAD6, 0x93000A)
    static let onErrorContainer = dynamic(0x410002, 0xFFDAD6)
    /// background = surface.
    static let background = dynamic(0xFBF8FF, 0x121318)
    static let onSurface = dynamic(0x1B1B21, 0xE4E1E9)
    static let surfaceVariant = dynamic(0xE3E1EC, 0x46464F)
    static let onSurfaceVariant = dynamic(0x46464F, 0xC7C5D0)
    /// Cards.
    static let surfaceContainer = dynamic(0xEFEDF4, 0x1F1F25)
    static let outline = dynamic(0x767680, 0x90909A)
    static let outlineVariant = dynamic(0xC7C5D0, 0x46464F)

    // MARK: Alert palette (identical in light and dark; text always white). Shield card and alert notifications only.

    enum Alert {
        static let warning = UIColor(rgb: 0xB35C00) // L-Z1: white text ≈ 4.7:1
        static let siren = UIColor(rgb: 0xD32F2F)
        static let sirenFlash = UIColor(rgb: 0x6A0F0F)
        static let sleep = UIColor(rgb: 0x1A237E)
        static let info = UIColor(rgb: 0x00695C)
        static let hint = UIColor(rgb: 0x424242)
        static let text = UIColor(rgb: 0xFFFFFF)
    }

    // MARK: Spacing (4, 8, 12, 16, 24, 32), shapes, touch target

    enum Space {
        static let xs: CGFloat = 4
        static let s: CGFloat = 8
        static let m: CGFloat = 12
        static let l: CGFloat = 16
        static let xl: CGFloat = 24
        static let xxl: CGFloat = 32
    }

    enum Radius {
        static let small: CGFloat = 8
        static let medium: CGFloat = 16
        static let large: CGFloat = 24
    }

    static let minTouchTarget: CGFloat = 48

    // MARK: Typography (system font, Dynamic Type; mirrors the Material 3 roles of 04 §3)

    enum Typography {
        /// headlineMedium Bold.
        static let screenTitle = Font.title.bold()
        /// titleMedium (section headers, in `primary`).
        static let section = Font.headline
        /// headlineSmall SemiBold (stat tiles).
        static let hero = Font.title2.weight(.semibold)
        /// Very large counter on the walking screen.
        static let counter = Font.system(size: 72, weight: .bold, design: .rounded)
        /// labelLarge.
        static let label = Font.subheadline.weight(.medium)
        /// bodyLarge.
        static let body = Font.body
        /// bodySmall (captions, in `onSurfaceVariant`).
        static let caption = Font.footnote
    }

    private static func dynamic(_ light: UInt32, _ dark: UInt32) -> Color {
        Color(uiColor: UIColor { traits in
            traits.userInterfaceStyle == .dark ? UIColor(rgb: dark) : UIColor(rgb: light)
        })
    }
}

extension UIColor {
    /// Opaque color from a 0xRRGGBB value.
    convenience init(rgb: UInt32) {
        self.init(
            red: CGFloat((rgb >> 16) & 0xFF) / 255,
            green: CGFloat((rgb >> 8) & 0xFF) / 255,
            blue: CGFloat(rgb & 0xFF) / 255,
            alpha: 1
        )
    }
}
