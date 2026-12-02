import React from 'react';
import { fireEvent } from '@testing-library/react-native';
import { renderWithProviders } from '../../../../test/testUtils';
import { FindSocietyStep } from '../screens/steps/FindSocietyStep';

describe('FindSocietyStep Component', () => {
  const mockOnSelectSociety = jest.fn();
  const mockOnBack = jest.fn();
  const mockOnHelp = jest.fn();

  beforeEach(() => {
    jest.clearAllMocks();
  });

  it('renders society selection header and mock communities', async () => {
    const screen = await renderWithProviders(
      <FindSocietyStep
        onSelectSociety={mockOnSelectSociety}
        onBack={mockOnBack}
        onHelp={mockOnHelp}
      />
    );

    expect(screen.getByText('Select your society')).toBeTruthy();
    expect(screen.getByPlaceholderText('Search by society name or location')).toBeTruthy();
    expect(await screen.findByText('Greenwood Heights')).toBeTruthy();
  });

  it('filters societies when user types in search input', async () => {
    const screen = await renderWithProviders(
      <FindSocietyStep
        onSelectSociety={mockOnSelectSociety}
        onBack={mockOnBack}
        onHelp={mockOnHelp}
      />
    );

    const input = screen.getByPlaceholderText('Search by society name or location');
    fireEvent.changeText(input, 'NonexistentXYZ');

    expect(await screen.findByText('No community found')).toBeTruthy();
  });

  it('calls onSelectSociety when continue button is pressed', async () => {
    const screen = await renderWithProviders(
      <FindSocietyStep
        onSelectSociety={mockOnSelectSociety}
        onBack={mockOnBack}
        onHelp={mockOnHelp}
      />
    );

    await screen.findByText('Greenwood Heights');
    const continueBtn = screen.getByText('Continue');
    fireEvent.press(continueBtn);

    expect(mockOnSelectSociety).toHaveBeenCalled();
  });
});
