import { StyleSheet } from 'react-native';
import { FONT_FAMILY_INTER_MEDIUM, FONT_FAMILY_INTER_SEMIBOLD } from '../../../shared/theme/typography';

export const createOverlayTopStyle = (top: number) => ({ top });
export const createAccentStripStyle = (backgroundColor: string) => ({ backgroundColor });
export const createIconBadgeStyle = (backgroundColor: string) => ({ backgroundColor });
export const createTextColorStyle = (color: string) => ({ color });

export const styles = StyleSheet.create({
  overlay: {
    position: 'absolute',
    left: 16,
    right: 16,
    zIndex: 9999,
    alignItems: 'center',
  },
  pressable: {
    width: '100%',
    maxWidth: 460,
    borderRadius: 16,
    overflow: 'hidden',
    shadowColor: '#04120F',
    shadowOffset: { width: 0, height: 10 },
    shadowOpacity: 0.16,
    shadowRadius: 20,
    elevation: 8,
  },
  blurCard: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingVertical: 12,
    paddingRight: 14,
    paddingLeft: 0,
    borderRadius: 16,
    borderWidth: 1,
    borderColor: 'rgba(255,255,255,0.22)',
  },
  accentStrip: {
    width: 4,
    alignSelf: 'stretch',
    marginRight: 12,
  },
  iconBadge: {
    width: 34,
    height: 34,
    borderRadius: 17,
    alignItems: 'center',
    justifyContent: 'center',
    marginRight: 10,
  },
  textCol: {
    flex: 1,
    marginRight: 8,
  },
  title: {
    fontFamily: FONT_FAMILY_INTER_SEMIBOLD,
    fontSize: 13.5,
  },
  message: {
    fontFamily: FONT_FAMILY_INTER_MEDIUM,
    fontSize: 12,
    marginTop: 2,
  },
});
